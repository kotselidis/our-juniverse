package demo.sun;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongConsumer;

/** Maps, photos and tables from NASA, JPL and others. Each one is downloaded once, and stays in a folder of this computer. */
final class Store {

    private final Path folder;
    private final ConcurrentHashMap<String, Object> busy = new ConcurrentHashMap<>();
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();

    Store(Path folder) {
        this.folder = folder;
    }

    Path path(String name) {
        return folder.resolve(name);
    }

    Path get(String name, String from) throws IOException, InterruptedException {
        return get(name, from, null, n -> { });
    }

    /** @param sha256 null if the sender may make it anew each time @param progress hears how many bytes are here */
    Path get(String name, String from, String sha256, LongConsumer progress) throws IOException, InterruptedException {
        var to = folder.resolve(name);
        synchronized (busy.computeIfAbsent(name, n -> new Object())) {
            if (Files.exists(to)) {
                return to;
            }
            Files.createDirectories(to.getParent());
            var part = Files.createTempFile(to.getParent(), "download", ".part");
            try {
                var request = HttpRequest.newBuilder(URI.create(from)).header("User-Agent", "until-the-sun-goes-out/1.0").timeout(Duration.ofMinutes(3)).build();
                var response = http.send(request, BodyHandlers.ofInputStream());
                try (var in = response.body(); var out = Files.newOutputStream(part)) {
                    if (response.statusCode() != 200) {
                        throw new IOException(URI.create(from).getHost() + " answered " + response.statusCode() + " for " + name);
                    }
                    byte[] piece = new byte[1 << 18];
                    long have = 0;
                    for (int n; (n = in.read(piece)) >= 0;) {
                        out.write(piece, 0, n);
                        have += n;
                        progress.accept(have);
                    }
                    long all = response.headers().firstValueAsLong("Content-Length").orElse(have);
                    if (have != all) {
                        throw new IOException("Only a part of " + name + " arrived");
                    }
                }
                if (sha256 != null && !sha256.equals(sha256(part))) {
                    throw new IOException("The download of " + name + " is damaged");
                }
                return Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(part);
            }
        }
    }

    private static String sha256(Path file) throws IOException {
        try (var in = Files.newInputStream(file)) {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] piece = new byte[1 << 18];
            for (int n; (n = in.read(piece)) >= 0;) {
                digest.update(piece, 0, n);
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every JDK has it
        }
    }
}
