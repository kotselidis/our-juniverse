package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** JBang starts the demo from a list of files. Nothing may be missing there. */
class LauncherTest {

    @Test
    void jbangKnowsEveryFileAndVersion() throws IOException {
        var launcher = Files.readAllLines(Path.of("Juniverse.java"));
        var listed = launcher.stream().filter(l -> l.startsWith("//SOURCES ") || l.startsWith("//FILES ")).map(l -> l.substring(Math.max(l.indexOf(' '), l.indexOf('=')) + 1))
                .collect(Collectors.toCollection(TreeSet::new));
        try (var files = Files.walk(Path.of("src/main"))) {
            assertEquals(files.filter(Files::isRegularFile).filter(f -> !f.getFileName().toString().startsWith(".")).map(Path::toString).collect(Collectors.toCollection(TreeSet::new)), listed);
        }
        String pom = Files.readString(Path.of("pom.xml")), all = String.join("\n", launcher);
        for (String line : Worlds.lines("versions.properties")) {
            String[] w = line.split("=");
            assertTrue(pom.contains("<" + w[0] + ".version>" + w[1] + "<"), line);
            assertTrue(all.contains(":" + w[1]), line);
        }
    }
}
