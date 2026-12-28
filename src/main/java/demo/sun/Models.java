package demo.sun;

import java.io.EOFException;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.StreamSupport;

/** The language models on this computer: finds them, shows folders to choose one from, and says in plain words why one does not run. */
final class Models {

    /** @param folder where it is, with ~ for the home folder @param bytes of all its parts */
    record Found(String name, String path, String folder, long bytes) {
    }

    /** @param up the folder above, or null @param file true if the path is a file, and no folder */
    record Folder(String path, String up, boolean file, List<Sub> folders, List<Found> models) {
    }

    record Sub(String name, String path) {
    }

    /** For one short answer. */
    static final java.time.Duration PATIENCE = java.time.Duration.ofMinutes(1);

    /** The model runs, but not in any useful way. */
    static final class TooSlow extends RuntimeException {
        TooSlow() {
            super("A test question of one line had no complete answer after " + PATIENCE.toSeconds() + " seconds");
        }
    }

    private static final Path HOME = Path.of(System.getProperty("user.home"));
    /** Where browsers and other programs put models. */
    private static final List<String> USUAL = List.of("Downloads", "models", ".jitllm", ".lmstudio/models", ".cache/lm-studio/models", ".cache/huggingface/hub", ".langchain4j/models");
    private static final int DEEP = 6;
    private static final long LONGEST = 2_000_000_000; // ns to search
    private static final Pattern PART = Pattern.compile("(.*)-(\\d{5})-of-(\\d{5})\\.gguf", Pattern.CASE_INSENSITIVE);

    private Models() {
    }

    /** The models in the usual folders, the newest first. */
    static List<Found> found() {
        return found(USUAL.stream().map(HOME::resolve).toList());
    }

    static List<Found> found(List<Path> folders) {
        long end = System.nanoTime() + LONGEST;
        var found = new LinkedHashMap<Path, Long>(); // and when it came
        for (var folder : folders) {
            try {
                Files.walkFileTree(folder, Set.<FileVisitOption>of(), DEEP, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes about) {
                        if (isModel(file)) {
                            found.put(file, about.lastModifiedTime().toMillis());
                        }
                        return System.nanoTime() > end ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path file, IOException e) {
                        return FileVisitResult.CONTINUE; // not ours to read
                    }

                    @Override
                    public FileVisitResult postVisitDirectory(Path folder, IOException e) {
                        return FileVisitResult.CONTINUE;
                    }
                });
            } catch (IOException e) { // this folder is not here
                continue;
            }
        }
        return found.entrySet().stream().sorted(java.util.Map.Entry.<Path, Long>comparingByValue().reversed()).map(e -> model(e.getKey())).toList();
    }

    /** What is in a folder. @param text a path, or nothing for the folder of the downloads */
    static Folder look(String text) throws IOException {
        Path downloads = HOME.resolve("Downloads");
        Path path = text == null || text.isBlank() ? Files.isDirectory(downloads) ? downloads : HOME : Guide.path(text).toAbsolutePath().normalize();
        if (Files.isRegularFile(path)) {
            return new Folder(path.toString(), null, true, List.of(), List.of());
        }
        var folders = new ArrayList<Sub>();
        var models = new ArrayList<Found>();
        try (var all = Files.newDirectoryStream(path)) {
            for (var one : all) {
                if (isModel(one)) {
                    models.add(model(one));
                } else if (!one.getFileName().toString().matches("[.$].*") && Files.isDirectory(one)) {
                    folders.add(new Sub(one.getFileName().toString(), one.toString()));
                }
            }
        } catch (java.nio.file.DirectoryIteratorException e) {
            throw e.getCause();
        }
        if (path.getParent() == null && FileSystems.getDefault().getSeparator().equals("\\")) { // the other drives of Windows
            StreamSupport.stream(FileSystems.getDefault().getRootDirectories().spliterator(), false).filter(r -> !r.equals(path)).forEach(r -> folders.add(new Sub(r.toString(), r.toString())));
        }
        folders.sort(Comparator.comparing(Sub::name, String.CASE_INSENSITIVE_ORDER));
        models.sort(Comparator.comparing(Found::name, String.CASE_INSENSITIVE_ORDER));
        return new Folder(path.toString(), path.getParent() == null ? null : path.getParent().toString(), false, folders, models);
    }

    /** Whether to offer it. Of a model in several files only the first counts. What sees pictures for a model is none itself. */
    private static boolean isModel(Path file) {
        String name = file.getFileName() == null ? "" : file.getFileName().toString();
        var part = PART.matcher(name);
        return name.toLowerCase().endsWith(".gguf") && !name.startsWith(".") && !name.toLowerCase().startsWith("mmproj") && (!part.matches() || Integer.parseInt(part.group(2)) == 1) && Files.isRegularFile(file);
    }

    private static Found model(Path file) {
        String name = file.getFileName().toString();
        long bytes = size(file);
        var part = PART.matcher(name);
        if (part.matches()) {
            for (int i = 2; i <= Integer.parseInt(part.group(3)); i++) {
                bytes += size(file.resolveSibling("%s-%05d-of-%s.gguf".formatted(part.group(1), i, part.group(3))));
            }
            name = part.group(1);
        }
        Path folder = file.toAbsolutePath().getParent();
        return new Found(name.replaceFirst("(?i)\\.gguf$", ""), file.toAbsolutePath().toString(), folder.startsWith(HOME) ? Path.of("~").resolve(HOME.relativize(folder)).toString() : folder.toString(), bytes);
    }

    private static long size(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            return 0; // this part is missing, and jitLLM will say so
        }
    }

    /** Why this model does not run, for somebody who has never heard of any of this. @param jitllm its version */
    static String why(Throwable trouble, Path file, String jitllm) {
        String name = file.getFileName() == null ? file.toString() : file.getFileName().toString();
        for (Throwable t = trouble; t != null; t = t.getCause()) {
            String kind = t.getClass().getSimpleName();
            String said = t.getMessage() == null ? "" : t.getMessage();
            if (t instanceof AccessDeniedException) {
                return "This program is not allowed to read " + name + ". Check the permissions of the file.";
            }
            if (said.contains("header.magic")) {
                return name + " is not a GGUF model, whatever its name says. Sometimes a browser saves a web page instead of the model. Download it again.";
            }
            if (t instanceof EOFException || said.contains("past the end of the file")) {
                return name + " is not complete. The download probably stopped too early, or is still running. Download it again.";
            }
            var part = Pattern.compile("load the first part, (.+\\.gguf)").matcher(said);
            if (part.find()) {
                return name + " is only one part of a model. Choose the first part, " + part.group(1) + ".";
            }
            if (said.matches("(?s)Part \\d+ of \\d+ not found.*")) {
                return "A part of this model is missing: " + said.replaceFirst("(?s)^.*[/\\\\]", "") + ". All its parts have to be in the same folder.";
            }
            if (t instanceof NoSuchFileException || t instanceof FileNotFoundException) {
                return "There is no file " + file + ". Was it moved?";
            }
            var unknown = Pattern.compile("No model provider recognizes.*general\\.architecture=([^,\\s]+)", Pattern.DOTALL).matcher(said);
            if (unknown.find()) {
                return "jitLLM " + jitllm + " cannot run this kind of model (" + unknown.group(1) + "). Take one of the recommended models.";
            }
            var packed = Pattern.compile(" is (\\w+), for which this backend has no device storage").matcher(said);
            if (packed.find()) {
                return "jitLLM " + jitllm + " cannot run this file on this graphics card, because its numbers are packed as " + packed.group(1) + ". Take another version of the model, or one of the recommended models.";
            }
            if (t instanceof TooSlow) {
                return name + " is much too slow here, probably because it does not fit into the memory for the GPU. " + smaller();
            }
            if (t instanceof OutOfMemoryError || kind.equals("InsufficientDeviceMemoryException") || kind.equals("DeviceMemoryExhaustedException") || said.contains("OutOfMemory") || said.contains("tornado.device.memory")) {
                return "There is not enough memory for " + name + ". " + smaller();
            }
            if (kind.equals("TornadoBackendNotFound") || kind.equals("TornadoDeviceNotFound")) {
                return "jitLLM found no graphics card that it can use.";
            }
        }
        return "jitLLM " + jitllm + " knows " + name + ", but could not run it on this computer. Take one of the recommended models.";
    }

    private static String smaller() {
        return "Take a smaller model, or, if your computer has more memory, start the demo with a higher GPU_MEMORY than " + System.getenv().getOrDefault("GPU_MEMORY", "20GB") + ".";
    }

    /** What the libraries said themselves, from the outside in, for a report. */
    static String details(Throwable trouble) {
        var all = new ArrayList<String>();
        for (Throwable t = trouble; t != null && all.size() < 6; t = t.getCause()) {
            String line = (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage()).replaceAll("\u001B?\\[\\d+m", "").strip();
            if (all.isEmpty() || !all.getLast().contains(line)) {
                all.add(line.length() > 400 ? line.substring(0, 400) + "…" : line);
            }
        }
        return String.join("\n", all);
    }
}
