package demo.sun;

import com.qxotic.jinfer.models.kokoro.Kokoro;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.lang.foreign.Arena;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.jboss.logging.Logger;

/**
 * The narrator: Kokoro, a speech network, in jinfer. It runs on the CPU, because the GPU has a solar system to draw. How the stories sound is written down in speech.txt, so nobody has to install a
 * pronunciation program. What it said once is kept as a file.
 */
@Singleton
public class Voice {

    private static final Logger LOG = Logger.getLogger("Voice");
    private static final String FROM = "https://huggingface.co/simonfxr/kokoro.cpp-GGUF/resolve/c64650d0950e0b718b6eeb2f18620e25daf5c90b/";
    private static final double SPEED = 0.86; // calm

    /** @param text a checksum of what is said @param breaths how it sounds */
    record Speech(String text, List<String> breaths) {
    }

    /** What the narrator does. @param last such as "14 s of speech in 1.9 s" @param faster than somebody speaks */
    record Work(String last, double faster, boolean busy) {
    }

    @Inject
    Space space;
    @Inject
    Music music;

    private final ExecutorService thread = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("voice").daemon().factory());
    private final Map<String, Speech> speeches = speeches();
    private Kokoro speech;
    private Kokoro.State state;
    private Map<Integer, Integer> sounds;
    private volatile Work work = new Work("", 0, false);

    static Map<String, Speech> speeches() {
        var all = new HashMap<String, Speech>();
        try {
            for (String line : Worlds.lines("speech.txt")) {
                String[] w = line.split("\\|");
                all.put(w[0], new Speech(w[1], List.of(w[2].split("¦"))));
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return all;
    }

    void stop(@Observes ShutdownEvent event) {
        thread.shutdownNow();
    }

    Work work() {
        return work;
    }

    boolean knows(String id) {
        return speeches.containsKey(id);
    }

    /** @return a WAV file with a story. The first time it takes a moment. */
    Path story(String id) throws Exception {
        var said = speeches.get(id);
        var file = space.store().path("voice/" + id + "-" + said.text + "-heart.wav");
        return Files.exists(file) ? file : thread.submit(() -> Files.exists(file) ? file : speak(id, said, file)).get();
    }

    /** Prepares all stories while nobody waits for one, the life of the Sun first, so that they begin at once. */
    void start(@Observes StartupEvent event) {
        Thread.ofVirtual().start(() -> {
            try {
                while (!space.ready() || space.count() == 0 && space.asteroids().isEmpty()) {
                    Thread.sleep(500);
                }
                music.get("tonight");
                music.get("life");
                for (String file : List.of("life.txt", "stories.txt")) {
                    for (String line : Worlds.lines(file)) {
                        story(line.substring(0, line.indexOf('|')));
                    }
                }
            } catch (Exception e) {
                LOG.warn("The narrator could not prepare everything: " + e.getMessage());
            }
        });
    }

    private Path speak(String id, Speech said, Path to) throws Exception {
        work = new Work("", work.faster, true);
        try {
            if (speech == null) {
                LOG.info("Getting the narrator's voice, 164 MB, only this once");
                var model = space.store().get("voice/kokoro-82m-f16.gguf", FROM + "kokoro-82m-f16.gguf", "597926de84f5550e1526ce0abde4e496209d464afc9274d8603d14f3c04d1f67", n -> { });
                var heart = space.store().get("voice/kokoro-voice-af_heart.gguf", FROM + "voices/kokoro-voice-af_heart.gguf", "c2f44076dfb8f9c098a85d634f6d6b46b038f80e3afdf695ff3b90f6d9ef473f", n -> { });
                speech = Kokoro.load(model, heart, Arena.ofAuto());
                state = speech.newState();
                sounds = new HashMap<>();
                String[] tokens = speech.configuration().tokens();
                for (int i = 0; i < tokens.length; i++) {
                    if (tokens[i] != null && !tokens[i].isEmpty()) {
                        sounds.put(tokens[i].codePointAt(0), i);
                    }
                }
            }
            long begin = System.nanoTime();
            var parts = new ArrayList<float[]>();
            int rate = speech.configuration().sampleRate();
            for (String breath : said.breaths) {
                parts.add(speech.synthesize(state, breath.codePoints().filter(sounds::containsKey).map(sounds::get).toArray(), SPEED, 0));
                parts.add(new float[rate / 4]);
            }
            byte[] wav = wav(parts, rate);
            double lasts = (wav.length - 44) / 2.0 / rate, took = (System.nanoTime() - begin) / 1e9;
            work = new Work("%.0f s of speech in %.1f s".formatted(lasts, took), lasts / took, false);
            LOG.infof("%s: %s on the CPU", id, work.last);
            var part = Files.createTempFile(to.getParent(), "voice", ".part");
            Files.write(part, wav);
            return Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            if (work.busy) {
                work = new Work("", 0, false);
            }
        }
    }

    private static byte[] wav(List<float[]> parts, int rate) {
        int length = parts.stream().mapToInt(p -> p.length).sum();
        var file = Sound.wav(length, 1, rate);
        for (float[] part : parts) {
            for (float value : part) {
                file.putShort((short) Math.round(Math.clamp(value, -1f, 1f) * 32767));
            }
        }
        return file.array();
    }
}
