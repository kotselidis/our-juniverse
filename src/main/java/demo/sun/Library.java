package demo.sun;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.ServiceUnavailableException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.StreamingOutput;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Facts, photos, stories and credits. */
@Singleton
@Path("/api")
public class Library {

    record Photo(String title, String date, String credit, String text, String file) {
    }

    record Shown(String id, String title, String date, String credit, String text) {
    }

    record Moon(String id, String name, double radius) {
    }

    /** @param radius km, and 0 for unknown numbers @param gravity m/s2 @param escape km/s @param density g/cm3 @param day in hours @param year in days @param distance from what it goes around, in km @param guess true if the size is only a guess */
    record About(String id, String name, String parent, String parentName, double radius, double mass, double gravity, double escape, double density, double day, double year, double distance, double eccentricity, String source, String clouds, String story, boolean guess, List<Shown> photos, List<Moon> moons) {
    }

    record Tile(String id, String name, String parent, boolean story) {
    }

    /** @param worlds with a story, for the buttons and the tour */
    record Start(List<Tile> worlds, int moons) {
    }

    /** @param sun,heavy points of each star: its step in the table, heat in K, and light */
    record Story(List<Life.Chapter> chapters, List<double[]> sun, List<double[]> heavy) {
    }

    /** @param photos what the craft or its crew saw there @param radio true if we hear the radio instead of the narrator @param heard second of the recording when the picture begins @param seconds that the chapter takes, or 0 */
    record Leg(String id, String title, String when, String text, List<Shown> photos, boolean radio, double heard, double seconds) {
    }

    record Trip(String id, String name, String who, String line, List<Leg> chapters) {
    }

    private static final double G = 6.6743e-11;

    @Inject
    Space space;
    @Inject
    Voice voice;
    @Inject
    Guide guide;
    @Inject
    Music music;
    @Inject
    Engine engine;
    @Inject
    ObjectMapper json;

    private Map<String, Photo> photos;

    private synchronized Map<String, Photo> photos() {
        if (photos == null) {
            photos = json.readValue(Library.class.getResourceAsStream("/data/photos.json"), new TypeReference<>() { });
        }
        return photos;
    }

    private Worlds worlds() {
        if (!space.ready()) {
            throw new ServiceUnavailableException(1L);
        }
        return space.worlds();
    }

    private World world(String id) {
        worlds();
        var world = space.world(id);
        if (world == null) {
            throw new NotFoundException();
        }
        return world;
    }

    @GET
    @Path("/worlds")
    public Start all() {
        var all = worlds().all;
        return new Start(all.stream().filter(World::known).map(w -> new Tile(w.id(), w.name(), w.parent() == null ? null : w.parent().id(), !w.story().isEmpty())).toList(), (int) all.stream().filter(World::moon).count());
    }

    @GET
    @Path("/world/{id}")
    public About about(@PathParam("id") String id) {
        var w = world(id);
        double r = w.radius() * 1000, m = w.mass() * 1e24;
        boolean both = r > 0 && m > 0;
        double year = 0, distance = 0, e = 0;
        if (w.parent() != null) {
            var orbit = w.planet() >= 0 ? Planets.orbit(w.planet(), Orbit.J2000) : w.orbit();
            year = 2 * Math.PI / Math.abs(orbit.n());
            distance = orbit.a() * Orbit.AU;
            e = orbit.e();
        }
        var shown = new ArrayList<Shown>();
        for (String p : w.photos()) {
            var photo = shown(p);
            if (photo != null) {
                shown.add(photo);
            }
        }
        var moons = worlds().all.stream().filter(x -> x.moon() && x.parent() == w).sorted(java.util.Comparator.comparing((World x) -> !x.known()).thenComparingDouble(x -> -x.radius())).map(x -> new Moon(x.id(), x.name(), x.radius())).toList();
        return new About(w.id(), w.name(), w.parent() == null ? null : w.parent().id(), w.parent() == null ? null : w.parent().name(), w.radius(), w.mass(), both ? G * m / (r * r) : 0, both ? Math.sqrt(2 * G * m / r) / 1000 : 0, both ? m / (4 / 3.0 * Math.PI * r * r * r) / 1000 : 0, w.day(), year, distance, e,
                w.source(), w.id().equals("earth") ? space.maps().day : null, w.story(), id.startsWith("r"), shown, moons);
    }

    private Shown shown(String id) {
        var photo = photos().get(id);
        return photo == null ? null : new Shown(id, photo.title, photo.date, photo.credit, photo.text);
    }

    @GET
    @Path("/missions")
    public List<Trip> missions() {
        worlds();
        return space.missions().all.stream().map(m -> new Trip(m.id(), m.name(), m.who(), m.line(), m.chapters().stream().map(c -> leg(m.id(), c)).toList())).toList();
    }

    private Leg leg(String mission, Missions.Chapter c) {
        boolean radio = c.look().equals("land");
        return new Leg(c.id(), c.title(), c.when(), c.text(), c.photos().stream().map(this::shown).filter(java.util.Objects::nonNull).toList(), radio, radio ? space.landing(mission).heard + space.landing(mission).seconds(c.from()) : 0, radio ? (c.to() - c.from()) * 86_400 : 0);
    }

    /** What the crew and Houston said while they landed, as it was recorded. */
    @GET
    @Path("/radio/{mission}")
    public Response radio(@PathParam("mission") String id) throws Exception {
        worlds();
        var landing = space.landing(id);
        if (landing == null) {
            throw new NotFoundException();
        }
        String kind = landing.radio.substring(landing.radio.lastIndexOf('.')); // the voices from Mars come with a film
        return kept(space.store().get("radio/" + id + kind, landing.radio, landing.sha256, n -> { }).toFile(), kind.equals(".mp4") ? "audio/mp4" : "audio/mpeg");
    }

    @GET
    @Path("/find")
    public List<Space.Found> find(@QueryParam("q") String text) {
        return space.find(text == null || text.length() > 60 ? "" : text);
    }

    @GET
    @Path("/photo/{id}")
    @Produces("image/jpeg")
    public Response photo(@PathParam("id") String id) throws Exception {
        var photo = photos().get(id);
        if (photo == null) {
            throw new NotFoundException();
        }
        worlds();
        return kept(space.store().get("photos/" + id + ".jpg", photo.file).toFile());
    }

    @GET
    @Path("/voice/{id}")
    @Produces("audio/wav")
    public Response voice(@PathParam("id") String id) throws Exception {
        worlds();
        if (!voice.knows(id)) {
            throw new NotFoundException();
        }
        return kept(voice.story(id).toFile());
    }

    @GET
    @Path("/music/{name}")
    @Produces("audio/wav")
    public Response music(@PathParam("name") String name) throws Exception {
        worlds();
        if (!List.of("tonight", "life").contains(name)) {
            throw new NotFoundException();
        }
        return kept(music.get(name).toFile());
    }

    /** The chapters of the Sun's life, and the way of both stars through the diagram of heat and light. */
    @GET
    @Path("/life")
    public Story life() {
        worlds();
        return new Story(space.life().chapters, track(space.life().sun, 196), track(space.life().heavy, 208));
    }

    private static List<double[]> track(Star star, int from) {
        var points = new ArrayList<double[]>();
        for (int i = from; i < star.steps(); i += 3) {
            var s = star.at(i);
            points.add(new double[] {i, Math.round(s.heat()), s.light()});
        }
        return points;
    }

    @GET
    @Path("/towns")
    public List<Sky.Town> towns() {
        worlds();
        return space.sky().towns;
    }

    /** @param date such as 1985-03-14 @param time such as 21:30, both as clocks in that town showed them, or empty for now */
    record Night(String town, String country, String date, String time) {
    }

    /** @param voice where the text can be heard, sentence by sentence */
    record Told(Sky.Told sky, String clock, List<String> voice) {
    }

    private List<String> spoken = List.of(); // about the last sky
    private List<String> heard = List.of(); // about the last star

    /** @param voice where the text can be heard, sentence by sentence */
    record Tale(String text, List<String> voice) {
    }

    /** What there is to say about a star or a constellation. */
    @GET
    @Path("/star/{id}")
    public Tale star(@PathParam("id") String id) {
        worlds();
        String text = space.deep().tell(id, java.time.Year.now().getValue());
        if (text.isEmpty()) {
            throw new NotFoundException();
        }
        synchronized (this) {
            heard.forEach(voice::forget);
            heard = java.util.Arrays.stream(text.split("(?<=[.!?]) ")).map(voice::prepare).toList();
            return new Tale(text, heard);
        }
    }


    /** What stood above a town. The question comes as JSON and not in the address, so that nobody's birthday is written down in a log. */
    @POST
    @Path("/sky")
    @Consumes("application/json")
    public Told sky(Night night) {
        worlds();
        var town = space.sky().towns.stream().filter(t -> t.name().equals(night.town) && t.country().equals(night.country)).findFirst().orElseThrow(NotFoundException::new);
        var now = java.time.LocalDateTime.now(java.time.ZoneId.of(town.zone()));
        java.time.LocalDateTime time;
        try {
            time = night.date == null || night.date.isEmpty() ? now : java.time.LocalDate.parse(night.date).atTime(night.time == null || night.time.isEmpty() ? java.time.LocalTime.of(22, 0) : java.time.LocalTime.parse(night.time));
        } catch (java.time.DateTimeException e) {
            throw new jakarta.ws.rs.BadRequestException();
        }
        if (time.getYear() < 1000 || time.getYear() > 2999) {
            throw new jakarta.ws.rs.BadRequestException();
        }
        var told = space.sky().tell(space.worlds(), town, time, now);
        synchronized (this) {
            spoken.forEach(voice::forget);
            spoken = java.util.Arrays.stream(told.text().split("(?<=[.!?]) ")).map(voice::prepare).toList();
            return new Told(told, time.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")), spoken);
        }
    }

    @GET
    @Path("/tech")
    public Engine.Tech tech() throws Exception {
        worlds();
        return engine.now();
    }

    record Question(String text) {
    }

    record Model(String path) {
    }

    @GET
    @Path("/guide")
    public Guide.Status guide() {
        return guide.status();
    }

    /** Points to a language model. JSON only, so no other web page can do this. */
    @POST
    @Path("/guide")
    @Consumes("application/json")
    public Guide.Status use(Model model) {
        guide.use(model.path == null ? "" : model.path);
        return guide.status();
    }

    /** The language models in the usual folders of this computer. */
    @GET
    @Path("/models")
    public List<Models.Found> models(@HeaderParam("Host") String host) {
        ours(host);
        return Models.found();
    }

    /** A folder of this computer, to choose a model from. */
    @GET
    @Path("/folder")
    public Response folder(@HeaderParam("Host") String host, @QueryParam("path") String path) {
        ours(host);
        try {
            return Response.ok(Models.look(path)).build();
        } catch (java.nio.file.AccessDeniedException e) {
            return Response.status(403).build();
        } catch (java.io.IOException | java.nio.file.InvalidPathException e) {
            return Response.status(404).build();
        }
    }

    /** What is on this computer is only for a page from this computer, and not for one that gave itself its address. */
    private static void ours(String host) {
        if (host == null || !host.matches("(localhost|127\\.0\\.0\\.1)(:\\d+)?")) {
            throw new ForbiddenException();
        }
    }

    /** One line of JSON for each sentence, while the model writes. */
    @POST
    @Path("/ask")
    @Consumes("application/json")
    @Produces("application/x-ndjson")
    public StreamingOutput ask(Question question) {
        worlds();
        return out -> guide.ask(question.text == null ? "" : question.text, piece -> {
            try {
                out.write((json.writeValueAsString(piece) + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.flush();
            } catch (java.io.IOException e) { // nobody listens anymore
                guide.stop();
            }
        });
    }

    @GET
    @Path("/said/{id}")
    @Produces("audio/wav")
    public Response said(@PathParam("id") String id) throws Exception {
        byte[] sound = voice.said(id);
        if (sound == null) {
            throw new NotFoundException();
        }
        return Response.ok(sound).header("Cache-Control", "no-store").build();
    }

    private static Response kept(File file, String kind) {
        return Response.ok(file, kind).header("Cache-Control", "max-age=86400").build();
    }

    private static Response kept(File file) {
        return Response.ok(file).header("Cache-Control", "max-age=86400").build();
    }

    /** Everybody whose work is in here. The photos and maps come from the lists that the program itself uses, so none can be forgotten. */
    @GET
    @Path("/credits")
    public JsonNode credits() throws Exception {
        var all = (tools.jackson.databind.node.ObjectNode) json.readTree(Library.class.getResourceAsStream("/data/credits.json"));
        var names = new java.util.HashMap<String, String>();
        for (String line : Worlds.lines("worlds.txt")) {
            String[] w = line.split("\\|", -1);
            for (String p : w[10].strip().split(" ")) {
                names.putIfAbsent(p, w[1]);
            }
        }
        for (var m : space.missions().all) {
            m.chapters().forEach(c -> c.photos().forEach(p -> names.putIfAbsent(p, m.name())));
        }
        var maps = all.putArray("maps");
        for (String line : Worlds.lines("maps.txt")) {
            String[] m = line.split("\\|", -1);
            maps.addObject().put("name", m[0]).put("thanks", m[3]);
        }
        var shown = all.putArray("photos");
        photos().forEach((id, p) -> {
            if (names.containsKey(id)) {
                shown.addObject().put("id", id).put("world", names.get(id)).put("title", p.title).put("date", p.date).put("credit", p.credit);
            }
        });
        return all;
    }
}
