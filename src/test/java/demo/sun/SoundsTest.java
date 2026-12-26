package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class SoundsTest {

    /** The stories were written down by the original program, which also knows grammar. */
    @Test
    void itReadsLikeTheOriginal() throws Exception {
        var sounds = new Sounds();
        var known = Voice.speeches();
        int all = 0, same = 0;
        var wrong = new TreeMap<String, Integer>();
        for (String file : List.of("life.txt", "stories.txt", "missions.txt")) {
            for (String line : Worlds.lines(file)) {
                if (line.startsWith("*") || line.contains("|land ")) {
                    continue;
                }
                String[] ours = bare(String.join(" ", sounds.breaths(line.substring(line.lastIndexOf('|') + 1)))), theirs = bare(String.join(" ", known.get(line.substring(0, line.indexOf('|'))).breaths()));
                if (ours.length != theirs.length) {
                    wrong.merge("LENGTH " + line.substring(0, line.indexOf('|')), 1, Integer::sum);
                }
                all += theirs.length;
                for (int i = 0; i < Math.min(ours.length, theirs.length); i++) {
                    if (ours[i].equals(theirs[i])) {
                        same++;
                    } else {
                        wrong.merge(ours[i] + " for " + theirs[i], 1, Integer::sum);
                    }
                }
            }
        }
        System.out.println(same + " of " + all + " words");
        wrong.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(70).forEach(e -> System.out.print(e.getValue() + "x " + e.getKey() + "; "));
        assertTrue(same > 0.95 * all, same + " of " + all);
    }

    private static String[] bare(String sounds) {
        return sounds.replaceAll("[ˈˌ.,!?;:—]", "").strip().split(" +");
    }

    @Test
    void itReadsNumbers() {
        assertEquals("about three million six hundred forty three thousand kilometers", Sounds.plain("about 3,643,000 km"));
        assertEquals("minus two hundred twenty five degrees Celsius in nineteen seventy seven", Sounds.plain("-225 °C in 1977"));
        assertEquals("twenty four point one hours, the second of the nineteen eighties", Sounds.plain("24.1 hours, the 2nd of the 1980s"));
        assertEquals("two thousand five to twenty twenty six", Sounds.plain("2005–2026"));
        assertEquals("Voyager one at one point eight meters per second squared", Sounds.plain("Voyager 1 at 1.8 m/s2"));
    }
}
