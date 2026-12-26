package demo.sun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class FactsTest {

    /** For each question, a word that has to be in one of the facts for its answer. */
    @Test
    void itFindsWhatIsNeeded() throws Exception {
        var facts = new Facts(new Worlds(Small.known()), new Missions(), new Life().chapters, id -> null);
        String[][] asked = {{"Which moon has volcanoes?", "Io"}, {"What is the hottest planet?", "464"}, {"Why is Pluto not a planet?", "cleared"}, {"How did the Moon begin?", "young Earth"}, {"Could we breathe on Mars?", "breathe"}, {"Is there life on Europa?", "ocean"},
                {"What is the largest moon?", "Ganymede is the largest moon"}, {"When will the Sun die?", "Sun"}, {"Will the Sun explode?", "supernova"}, {"Who was the first on a comet?", "Philae"}, {"Why does Saturn have rings?", "rings"}, {"What did Huygens find?", "Huygens"}, {"Why do we have seasons?", "tilted"},
                {"What is a light-year?", "trillion"}, {"How cold is Neptune?", "-200"}, {"What is a black hole?", "black hole"}, {"How big is Titan?", "km wide"}, {"What is on the golden record?", "golden"}};
        for (String[] a : asked) {
            var found = facts.find(a[0], List.of(), 7);
            assertTrue(found.stream().anyMatch(f -> f.text().contains(a[1])), a[0] + " " + found.stream().map(Facts.Fact::from).toList());
        }
        assertTrue(facts.find("And how wide is it?", List.of("titan"), 7).stream().anyMatch(f -> f.text().startsWith("Titan") && f.text().contains("km wide")));
        assertTrue(facts.find("What happened to Cassini?", List.of(), 7).stream().filter(f -> f.from().startsWith("Mission Cassini")).count() > 2);
        assertTrue(facts.find("Who flew with Apollo 15?", List.of(), 7).stream().anyMatch(f -> f.text().contains("Irwin")));
        assertTrue(facts.weight("If I weigh 30 kg on Earth, how much is it on Mars?", List.of()).text().contains("11.4 kg on Mars"));
        assertEquals(null, facts.weight("How heavy is Mars?", List.of()));
        assertEquals(List.of("io", "jupiter"), facts.named("Io, a moon of Jupiter"));
        assertEquals(List.of(), facts.named("Which moon is the largest?"));
        System.out.println(facts.table());
        System.out.println(facts.find("How big is Ganymede?", List.of(), 2));
    }

    @Test
    void sentencesEndWhereTheyShould() {
        assertEquals(24, Guide.end("It is 4.5 AU away, yes. And then"));
        assertEquals(0, Guide.end("It is 4.5 AU away."));
        assertEquals("It is big.", Guide.clean("<think>\n\n</think>\n**It** is  big."));
    }

    @Test
    void pastedPathsAreUnderstood() {
        String home = System.getProperty("user.home");
        assertEquals(java.nio.file.Path.of(home + "/models/a b.gguf"), Guide.path(" '~/models/a\\ b.gguf' "));
        assertEquals(java.nio.file.Path.of(home + "\\models\\a.gguf"), Guide.path("\"~\\models\\a.gguf\""));
    }
}
