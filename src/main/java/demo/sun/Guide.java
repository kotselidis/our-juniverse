package demo.sun;

import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import org.beehive.jitllm.api.CancellationToken;
import org.beehive.jitllm.api.GenerationRequest;
import org.beehive.jitllm.api.GenerationSession;
import org.beehive.jitllm.api.LocalModel;
import org.beehive.jitllm.api.LocalModels;
import org.beehive.jitllm.api.ModelOptions;
import org.beehive.jitllm.api.TextGenerationModel;
import org.beehive.jitllm.api.ThinkingMode;
import org.beehive.jitllm.runtime.backend.BackendId;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

/** Answers questions about the solar system: looks up facts, and lets a language model say them in a few words. It runs in this process, and shares the GPU with the pictures. */
@Singleton
public class Guide {

    /** NONE: nobody has pointed to a model yet. */
    enum State {
        NONE, LOADING, READY, FAILED
    }

    /** @param problem why the model did not start, in plain words, or null @param details what jitLLM said, or null @param model its file */
    record Status(State state, String problem, String details, String model) {
    }

    /** @param text a finished sentence, or null @param voice where it can be heard @param world to fly to @param facts what the answer is based on, at the end @param tokens a second */
    record Piece(String text, String voice, String world, List<Facts.Fact> facts, String trouble, double tokens) {
    }

    private static final String RULES = """
            You are the narrator of a solar system demo, a warm and calm woman who talks with children and grown-ups. Somebody asks a question, and you get facts for the answer. Your answer is spoken aloud.
            Answer the question first, then add one interesting thing if it fits. Two or three short sentences, 50 words at most, in plain words.
            Use only the facts you get, the table below, and what was said before. Copy numbers from there, and round long ones. Never invent a number, a name or a date. Never calculate more than a simple comparison.
            If the facts do not answer the question, say that you do not know this, and tell something close to it that is in the facts.
            If the question is not about space, say kindly that you only know about space, and suggest a question about the solar system.
            The facts are for you: never mention facts, a table, a list or a source. No markdown, no lists, no headings, no emojis, no questions back.

            """;
    private static final int CONTEXT = 8192;
    private static final int FULL = 5500; // then a new conversation begins
    private static final Logger LOG = Logger.getLogger("Guide");

    @ConfigProperty(name = "sun.model")
    Optional<String> file;
    @Inject
    Space space;
    @Inject
    Voice voice;

    private final ExecutorService thread = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("guide").daemon().factory());
    private LocalModel model;
    private GenerationSession talk;
    private Facts facts;
    private List<String> before = List.of(); // worlds of the last question and its answer
    private volatile CancellationToken stop = new CancellationToken();
    private volatile Status status = new Status(State.NONE, null, null, null);

    void start(@Observes StartupEvent event) {
        if (file.isPresent() && !file.get().isBlank()) {
            use(file.get());
        }
    }

    Status status() {
        return status;
    }

    /** Loads a model, in place of the one before. @param file a GGUF file on this computer */
    synchronized void use(String file) {
        if (status.state == State.LOADING) {
            return;
        }
        stop();
        status = new Status(State.LOADING, null, null, null);
        thread.submit(() -> {
            Path path = null;
            try {
                while (!space.ready() || space.count() == 0 && space.asteroids().isEmpty()) { // one after the other
                    Thread.sleep(200);
                }
                long begin = System.nanoTime();
                path = path(file);
                if (Files.isDirectory(path)) {
                    status = new Status(State.FAILED, path + " is a folder. Choose the .gguf file in it.", null, null);
                    return;
                }
                if (!Files.isRegularFile(path)) {
                    throw new java.nio.file.NoSuchFileException(path.toString());
                }
                shut();
                before = List.of();
                facts = space.facts();
                open(path);
                space.share(true);
                var first = new StringBuilder();
                write("Facts:\n- Io has volcanoes.\nQuestion: Which moon has volcanoes?", first::append, new CancellationToken()); // reads its instructions, which takes the longest
                if (first.chars().noneMatch(Character::isLetter)) {
                    throw new IllegalStateException("The model answered a test question with \"" + first.toString().strip() + "\"");
                }
                var late = new CancellationToken();
                var clock = Thread.startVirtualThread(() -> {
                    try {
                        Thread.sleep(Models.PATIENCE);
                        late.cancel();
                    } catch (InterruptedException e) { // it answered in time
                        return;
                    }
                });
                long asked = System.nanoTime();
                write("Facts:\n- Mars has two moons.\nQuestion: How many moons does Mars have? One word.", piece -> { }, late); // as quick as every question from now on
                clock.interrupt();
                if (System.nanoTime() - asked > Models.PATIENCE.toNanos()) {
                    throw new Models.TooSlow();
                }
                status = new Status(State.READY, null, null, path.getFileName().toString());
                LOG.infof("Ready for questions after %.0f s: %s", (System.nanoTime() - begin) / 1e9, path.getFileName());
            } catch (Throwable t) {
                String why = Models.why(t, path == null ? Path.of(file) : path, Engine.versions().getOrDefault("jitllm", ""));
                String details = Models.details(t);
                LOG.errorf("No answers: %s\n%s", why, details.indent(11).stripTrailing());
                LOG.debug("The model did not start", t);
                try {
                    shut();
                } catch (RuntimeException e) { // what is half open may not close
                    LOG.debug("The model did not close", e);
                    talk = null;
                    model = null;
                }
                status = new Status(State.FAILED, why, details, null);
            } finally {
                space.share(false);
            }
        });
    }

    /** People paste paths with quotes around them, or the way a terminal writes them. */
    static Path path(String text) {
        return Path.of(text.strip().replaceAll("^(['\"])(.*)\\1$", "$2").replace("\\ ", " ").replaceFirst("^~(?=[/\\\\])", java.util.regex.Matcher.quoteReplacement(System.getProperty("user.home"))));
    }

    private void open(Path path) throws Exception {
        var gpu = BackendId.of(System.getProperty("os.name").startsWith("Mac") ? "metal" : "cuda");
        for (var thinking : new ThinkingMode[] {ThinkingMode.DISABLED, ThinkingMode.DEFAULT}) {
            try {
                model = LocalModels.load(path, ModelOptions.builder().contextLength(CONTEXT).backend(gpu).thinkingMode(thinking).build());
                talk = ((TextGenerationModel) model).newSession();
                return;
            } catch (IllegalArgumentException e) { // some models cannot think, and do not like to be told not to
                if (model != null) {
                    model.close();
                    model = null;
                }
                if (thinking == ThinkingMode.DEFAULT) {
                    throw e;
                }
            }
        }
    }

    /** Ends the answer that is being written, if there is one. */
    void stop() {
        stop.cancel();
    }

    /** Answers in pieces, each a sentence that can be spoken already. The last one has the facts. */
    void ask(String question, Consumer<Piece> to) {
        String asked = question.strip().replaceAll("\\s+", " ");
        if (status.state != State.READY || asked.isEmpty() || asked.length() > 300) {
            to.accept(new Piece(null, null, null, null, status.state != State.READY ? "The language model is not ready yet." : asked.isEmpty() ? "Ask something." : "That question is too long.", 0));
            return;
        }
        stop.cancel(); // a new question is more important
        var token = new CancellationToken();
        stop = token;
        try {
            thread.submit(() -> {
                if (token.isCancelled()) {
                    return;
                }
                space.share(true);
                try {
                    answer(asked, to, token);
                } catch (RuntimeException e) {
                    LOG.warn("No answer: " + e.getMessage());
                    LOG.debug("No answer", e);
                    to.accept(new Piece(null, null, null, null, "The language model could not answer: " + Models.details(e).lines().reduce((a, b) -> b).orElse("no reason given"), 0));
                } finally {
                    space.share(false);
                }
            }).get();
        } catch (InterruptedException | java.util.concurrent.ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    /** What may help with this question: where the worlds in it are now, and what is stored about them. */
    static List<Facts.Fact> look(Space space, Facts facts, String question, List<String> before) {
        var found = new ArrayList<Facts.Fact>();
        String small = question.toLowerCase();
        if (small.matches(".*\\b(far|distance|where|now|long|light|signal|away|close|closest|reach|travel|today|tonight)\\b.*")) {
            var worlds = new java.util.LinkedHashSet<>(space.shipsIn(small));
            worlds.addAll(facts.named(question).isEmpty() && worlds.isEmpty() ? before : facts.named(question));
            worlds.stream().filter(id -> !id.equals("earth")).limit(2).map(space::whereIs).filter(java.util.Objects::nonNull).forEach(found::add);
        }
        var weight = facts.weight(question, before);
        if (weight != null) {
            found.add(weight);
        }
        found.addAll(facts.find(question, before, 7));
        return found;
    }

    private void answer(String question, Consumer<Piece> to, CancellationToken token) {
        var found = look(space, facts, question, before);
        var say = new StringBuilder("Facts:\n");
        found.forEach(f -> say.append("- ").append(f.text()).append('\n'));
        if (found.isEmpty()) {
            say.append("- none\n");
        }
        if (talk.position() > FULL) {
            talk.reset();
        }
        var asked = facts.named(question);
        var open = new StringBuilder(); // the sentence that is being written
        var all = new StringBuilder();
        long[] time = new long[3]; // first and last word, and how many
        Consumer<String> sentence = text -> {
            String clean = clean(text);
            if (!clean.isEmpty() && !token.isCancelled()) {
                all.append(clean).append(' ');
                to.accept(new Piece(clean, voice.prepare(clean), null, null, null, 0));
            }
        };
        if (!before.isEmpty() && facts.named(question).isEmpty() && Facts.points(question)) {
            question += " (They mean " + space.worlds().get(before.getFirst()).name() + ".)";
        }
        write(say + "Question: " + question, piece -> {
            time[1] = System.nanoTime();
            time[0] = time[0] == 0 ? time[1] : time[0];
            time[2]++;
            open.append(piece);
            for (int end; (end = end(open)) > 0;) {
                sentence.accept(open.substring(0, end));
                open.delete(0, end);
            }
        }, token);
        sentence.accept(open.toString());
        var named = facts.named(all.toString());
        String fly = java.util.stream.Stream.concat(asked.stream(), named.stream()).filter(id -> !id.equals("earth") && !id.equals("sun")).findFirst().orElse(asked.isEmpty() ? null : asked.getFirst());
        before = fly == null ? before : List.of(fly);
        double rate = time[2] > 1 ? (time[2] - 1) * 1e9 / (time[1] - time[0]) : 0;
        LOG.infof("%s %.0f tokens/s", question, rate);
        if (!token.isCancelled()) {
            to.accept(new Piece(null, null, fly, found, null, rate));
        }
    }

    /** Where the first sentence ends, or 0 if it goes on. A thought of the model is no sentence. */
    static int end(CharSequence text) {
        String t = text.toString();
        if (t.stripLeading().startsWith("<think>")) {
            int done = t.indexOf("</think>");
            return done < 0 ? 0 : done + 8;
        }
        var end = java.util.regex.Pattern.compile("(?<!\\b(?:Mr|Dr|St|vs|approx|\\p{L}))[.!?]+[\"”']?\\s").matcher(t);
        return end.find() ? end.end() : 0;
    }

    static String clean(String text) {
        return text.replaceAll("(?s)<think>.*?(</think>|$)", "").replaceAll("[*#`_]", "").replaceAll("\\s+", " ").strip();
    }

    private void write(String say, Consumer<String> piece, CancellationToken token) {
        talk.generate(GenerationRequest.builder().systemPrompt(RULES + facts.table()).prompt(say).maxNewTokens(180).temperature(0f).cancellation(token).onEvent(e -> piece.accept(e.text())).build());
    }

    void close(@Observes ShutdownEvent event) throws Exception {
        stop.cancel();
        thread.submit(this::shut);
        thread.shutdown();
        thread.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS);
    }

    private void shut() {
        if (talk != null) {
            talk.close();
            talk = null;
        }
        if (model != null) {
            model.close();
            model = null;
        }
    }
}
