package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import org.beehive.jitllm.api.LocalModels;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModelsTest {

    @TempDir
    Path folder;

    private Path file(String name, int bytes) throws IOException {
        Path file = folder.resolve(name);
        Files.createDirectories(file.getParent());
        return Files.write(file, new byte[bytes]);
    }

    @Test
    void modelsAreFoundOnceEach() throws IOException {
        file("a/Small.gguf", 10);
        file("a/b/Big-00001-of-00002.gguf", 20);
        file("a/b/Big-00002-of-00002.gguf", 30);
        file("a/mmproj-Small.gguf", 5);
        file("a/notes.txt", 5);
        var found = Models.found(List.of(folder.resolve("a"), folder.resolve("a/b"), folder.resolve("missing")));
        assertEquals(List.of("Big", "Small"), found.stream().map(Models.Found::name).sorted().toList());
        assertEquals(50, found.stream().filter(m -> m.name().equals("Big")).findFirst().orElseThrow().bytes());
    }

    @Test
    void foldersCanBeOpened() throws IOException {
        file("Zoo/one.gguf", 1);
        file("ant/two.gguf", 1);
        file(".hidden/three.gguf", 1);
        file("Four.GGUF", 1);
        file("text.txt", 1);
        var here = Models.look(folder.toString());
        assertEquals(List.of("ant", "Zoo"), here.folders().stream().map(Models.Sub::name).toList());
        assertEquals(List.of("Four"), here.models().stream().map(Models.Found::name).toList());
        assertEquals(folder.getParent().toString(), here.up());
        assertTrue(Models.look("'" + folder.resolve("Four.GGUF") + "'").file());
        assertThrows(NoSuchFileException.class, () -> Models.look(folder.resolve("nothing").toString()));
    }

    /** Lets jitLLM fail for real, so that a new version with other words is noticed. */
    @Test
    void failuresAreExplained() throws Exception {
        Files.writeString(file("page.gguf", 0), "<!doctype html><html><body>Please sign in</body></html>");
        assertTrue(why("page.gguf").contains("is not a GGUF model"), why("page.gguf"));
        file("empty.gguf", 0);
        assertTrue(why("empty.gguf").contains("is not complete"), why("empty.gguf"));
        assertTrue(why("gone.gguf").contains("There is no file"), why("gone.gguf"));
        var split = new RuntimeException("Unexpected error", new IllegalArgumentException("M-00002-of-00002.gguf is part 2 of a 2-part model; load the first part, M-00001-of-00002.gguf"));
        assertTrue(Models.why(split, Path.of("M-00002-of-00002.gguf"), "3").endsWith("Choose the first part, M-00001-of-00002.gguf."));
        assertTrue(Models.why(new IllegalStateException("[X] No model provider recognizes a.gguf (30 metadata entries). general.architecture=kokoro, general.name=k"), Path.of("a.gguf"), "3").contains("(kokoro)"));
        assertTrue(Models.why(new RuntimeException("x", new OutOfMemoryError()), Path.of("a.gguf"), "3").contains("not enough memory"));
        assertTrue(Models.why(new Models.TooSlow(), Path.of("a.gguf"), "3").contains("GPU_MEMORY"));
        assertTrue(Models.why(new RuntimeException("[X] token_embd.weight is IQ4_NL, for which this backend has no device storage. It is not converted"), Path.of("a.gguf"), "3").contains("packed as IQ4_NL"));
        assertFalse(Models.details(split).isBlank());
    }

    private String why(String name) {
        Path file = folder.resolve(name);
        return Models.why(assertThrows(Exception.class, () -> LocalModels.load(file)), file, "3");
    }
}
