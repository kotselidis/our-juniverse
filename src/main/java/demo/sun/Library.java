package demo.sun;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.ServiceUnavailableException;
import jakarta.ws.rs.core.Response;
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

    /** @param photo what the craft saw there, or null */
    record Leg(String id, String title, String when, String text, Shown photo) {
    }

    record Trip(String id, String name, String who, String line, List<Leg> chapters) {
    }

    private static final double G = 6.6743e-11;

    @Inject
    Space space;
    @Inject
    Voice voice;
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
        return space.missions().all.stream().map(m -> new Trip(m.id(), m.name(), m.who(), m.line(), m.chapters().stream().map(c -> new Leg(c.id(), c.title(), c.when(), c.text(), shown(c.photo()))).toList())).toList();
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
    @Path("/tech")
    public Engine.Tech tech() throws Exception {
        worlds();
        return engine.now();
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
