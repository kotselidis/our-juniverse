package demo.sun;

import com.qxotic.jinfer.models.kokoro.Kokoro;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.lang.foreign.Arena;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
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
    private static final double SPEED = 0.88; // calm
    private static final double PAUSE = 0.55; // seconds between two breaths
    /** Half of a warm voice and half of one that nearly whispers. */
    private static final Map<String, String> VOICES = Map.of("af_heart", "c2f44076dfb8f9c098a85d634f6d6b46b038f80e3afdf695ff3b90f6d9ef473f", "af_nicole", "04bee67dd22b1eb687e50187c6851db96b6a1ebeee96daf5ec9448427a1bce42");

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
    private Map<Integer, Integer> tokens;
    private Sounds sounds;
    private final Map<String, java.util.concurrent.Future<byte[]>> said = new java.util.LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, java.util.concurrent.Future<byte[]>> eldest) {
            return size() > 24;
        }
    };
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
        var file = space.store().path("voice/" + id + "-" + said.text + "-soft.wav");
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
                for (String file : List.of("life.txt", "stories.txt", "missions.txt")) {
                    for (String line : Worlds.lines(file)) {
                        if (!line.startsWith("*") && !line.contains("|land ")) { // there we hear the radio
                            story(line.substring(0, line.indexOf('|')));
                        }
                    }
                }
            } catch (Exception e) {
                LOG.warn("The narrator could not prepare everything: " + e.getMessage());
            }
        });
    }

    /** Begins to say something new. @return the name under which {@link #said} has it */
    String prepare(String text) {
        String id = java.util.UUID.randomUUID().toString();
        var sound = thread.submit(() -> {
            if (sounds == null) {
                sounds = new Sounds();
            }
            return say("answer", sounds.breaths(text));
        });
        synchronized (said) {
            said.put(id, sound);
        }
        return id;
    }

    /** @return a WAV file, or null if it is long gone */
    byte[] said(String id) throws Exception {
        java.util.concurrent.Future<byte[]> sound;
        synchronized (said) {
            sound = said.get(id);
        }
        return sound == null || sound.isCancelled() ? null : sound.get();
    }

    /** Nobody wants to hear this any more. */
    void forget(String id) {
        synchronized (said) {
            var sound = said.get(id);
            if (sound != null) {
                sound.cancel(false);
            }
        }
    }

    private Path speak(String id, Speech said, Path to) throws Exception {
        byte[] wav = say(id, said.breaths);
        var part = Files.createTempFile(to.getParent(), "voice", ".part");
        Files.write(part, wav);
        return Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
    }

    private byte[] say(String id, List<String> breaths) throws Exception {
        work = new Work("", work.faster, true);
        try {
            if (speech == null) {
                LOG.info("Getting the narrator's voice, 164 MB, only this once");
                var model = space.store().get("voice/kokoro-82m-f16.gguf", FROM + "kokoro-82m-f16.gguf", "597926de84f5550e1526ce0abde4e496209d464afc9274d8603d14f3c04d1f67", n -> { });
                var voices = new ArrayList<byte[]>();
                for (var voice : VOICES.entrySet()) {
                    String name = "kokoro-voice-" + voice.getKey() + ".gguf";
                    voices.add(Files.readAllBytes(space.store().get("voice/" + name, FROM + "voices/" + name, voice.getValue(), n -> { })));
                }
                var soft = Files.write(space.store().path("voice/soft.gguf"), blend(voices.get(0), voices.get(1)));
                speech = Kokoro.load(model, soft, Arena.ofAuto());
                state = speech.newState();
                tokens = new HashMap<>();
                String[] all = speech.configuration().tokens();
                for (int i = 0; i < all.length; i++) {
                    if (all[i] != null && !all[i].isEmpty()) {
                        tokens.put(all[i].codePointAt(0), i);
                    }
                }
            }
            long begin = System.nanoTime();
            var parts = new ArrayList<float[]>();
            int rate = speech.configuration().sampleRate();
            for (String breath : breaths) {
                parts.add(soften(speech.synthesize(state, breath.codePoints().filter(tokens::containsKey).map(tokens::get).toArray(), SPEED, 0), rate));
                parts.add(new float[(int) (rate * PAUSE)]);
            }
            byte[] wav = wav(parts, rate);
            double lasts = (wav.length - 44) / 2.0 / rate, took = (System.nanoTime() - begin) / 1e9;
            work = new Work("%.0f s of speech in %.1f s".formatted(lasts, took), lasts / took, false);
            LOG.infof("%s: %s on the CPU", id, work.last);
            return wav;
        } finally {
            if (work.busy) {
                work = new Work("", 0, false);
            }
        }
    }

    /** A voice is a table of 510 x 256 numbers at the end of its file. The one in the middle between two voices is a voice too. */
    static byte[] blend(byte[] one, byte[] other) {
        int table = 510 * 256 * Float.BYTES, head = one.length - table;
        if (one.length != other.length || head < 0) {
            throw new IllegalArgumentException("These voices do not fit together");
        }
        var both = ByteBuffer.wrap(one.clone()).order(ByteOrder.LITTLE_ENDIAN);
        var second = ByteBuffer.wrap(other).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = head; i < one.length; i += Float.BYTES) {
            both.putFloat(i, (both.getFloat(i) + second.getFloat(i)) / 2);
        }
        return both.array();
    }

    /** Takes the edge off: everything above about 3,500 Hz, where S and T hiss, gets half as loud, and each breath begins and ends gently. */
    static float[] soften(float[] sound, int rate) {
        double follow = 1 - Math.exp(-2 * Math.PI * 3500 / rate), low = 0;
        int edge = Math.min(rate / 50, sound.length / 2);
        for (int i = 0; i < sound.length; i++) {
            low += follow * (sound[i] - low);
            double fade = Math.min(1, Math.min(i, sound.length - 1 - i) / (double) Math.max(1, edge));
            sound[i] = (float) ((low + 0.5 * (sound[i] - low)) * fade);
        }
        return sound;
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
