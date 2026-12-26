package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;
import org.junit.jupiter.api.Test;

class MusicTest {

    /** Otherwise the narrator would still say the old text. */
    @Test
    void everyStoryIsWrittenDownAsItIsNow() throws Exception {
        var speeches = Voice.speeches();
        for (String file : new String[] {"stories.txt", "life.txt", "missions.txt"}) {
            for (String line : Worlds.lines(file)) {
                if (line.startsWith("*") || line.contains("|land ")) {
                    continue; // there we hear the radio
                }
                String id = line.substring(0, line.indexOf('|'));
                var sum = new CRC32();
                sum.update(line.substring(line.lastIndexOf('|') + 1).strip().getBytes("UTF-8"));
                assertEquals("%08x".formatted(sum.getValue()), speeches.get(id).text(), id + " changed: run scripts/speak.py");
            }
        }
    }

    @Test
    void musicIsSoftAndHasNoSeam(@org.junit.jupiter.api.io.TempDir Path folder) throws Exception {
        Main.prepareGpu();
        var space = new Space();
        space.keepIn(folder);
        var music = new Music();
        music.space = space;
        for (String name : new String[] {"tonight", "life"}) {
            var sound = java.nio.ByteBuffer.wrap(Files.readAllBytes(music.get(name))).order(java.nio.ByteOrder.LITTLE_ENDIAN).position(44).slice().order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            int most = 0, jump = 0;
            double sum = 0;
            for (int i = 0; i < sound.limit(); i++) {
                most = Math.max(most, Math.abs(sound.get(i)));
                sum += (double) sound.get(i) * sound.get(i);
                jump = Math.max(jump, Math.abs(sound.get(i) - sound.get((i + 2) % sound.limit())));
            }
            System.out.printf("%s: %s, peak %d, mean %.0f, largest jump %d, at the seam %d%n", name, music.last(), most, Math.sqrt(sum / sound.limit()), jump, Math.abs(sound.get(0) - sound.get(sound.limit() - 2)));
            assertTrue(most > 20_000 && Math.sqrt(sum / sound.limit()) > 2000);
            assertTrue(Math.abs(sound.get(0) - sound.get(sound.limit() - 2)) <= jump && jump < 6000);
        }
        Files.createDirectories(Path.of("target/music"));
        for (String name : new String[] {"tonight", "life"}) {
            Files.copy(music.get(name), Path.of("target/music/" + name + ".wav"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
