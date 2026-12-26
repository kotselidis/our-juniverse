package demo.sun;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/** What the narrator can look up before an answer: numbers, stories, and the words of NASA about its photos. */
final class Facts {

    /** @param about id of a world, or null @param from who says so, for the page */
    record Fact(String about, String from, String text) {
    }

    private record Entry(Fact fact, Map<String, Integer> words, int length) {
    }

    private static final Set<String> EMPTY = Set.of(("a an the is are was were be been do does did has have had i you we it its he she they them this that these those there here of in on at to for from by with and or but not no so as than then what which who whom whose "
            + "where when why how much many can could would will shall should may might tell me about please my your our any some very really if ever long far say know think there's what's").split(" "));
    private static final Map<String, String> SAME = Map.ofEntries(Map.entry("biggest", "larg"), Map.entry("big", "larg"), Map.entry("large", "larg"), Map.entry("largest", "larg"), Map.entry("bigger", "larg"), Map.entry("hot", "hott"), Map.entry("hottest", "hott"), Map.entry("hotter", "hott"), Map.entry("warm", "hott"),
            Map.entry("cold", "temperatur"), Map.entry("coldest", "temperatur"), Map.entry("landed", "land"), Map.entry("landing", "land"), Map.entry("volcano", "volcan"), Map.entry("volcanoes", "volcan"), Map.entry("volcanic", "volcan"), Map.entry("humans", "people"), Map.entry("human", "people"), Map.entry("men", "people"), Map.entry("person", "people"), Map.entry("astronaut", "people"), Map.entry("astronauts", "people"),
            Map.entry("alien", "life"), Map.entry("aliens", "life"), Map.entry("living", "life"), Map.entry("live", "life"), Map.entry("lives", "life"), Map.entry("breathe", "air"), Map.entry("atmosphere", "air"), Map.entry("oxygen", "air"), Map.entry("heavy", "weigh"), Map.entry("weight", "weigh"), Map.entry("fast", "fast"), Map.entry("fastest", "fast"), Map.entry("speed", "fast"),
            Map.entry("begin", "birth"), Map.entry("began", "birth"), Map.entry("beginning", "birth"), Map.entry("born", "birth"), Map.entry("made", "birth"), Map.entry("make", "birth"), Map.entry("form", "birth"), Map.entry("formed", "birth"), Map.entry("created", "birth"), Map.entry("start", "birth"), Map.entry("started", "birth"), Map.entry("origin", "birth"), Map.entry("die", "end"), Map.entry("dies", "end"), Map.entry("explode", "supernova"), Map.entry("explodes", "supernova"), Map.entry("farthest", "far"), Map.entry("furthest", "far"), Map.entry("ring", "ring"), Map.entry("sea", "ocean"), Map.entry("seas", "ocean"), Map.entry("probe", "spacecraft"), Map.entry("sun's", "sun"));

    private static final Pattern WEIGHT = Pattern.compile("(\\d{1,6}(?:\\.\\d{1,3})?)\\s*(kg|kilo(?:gram)?s?|pounds?|lbs?)\\b");

    private final Worlds worlds;
    private final List<Entry> entries = new ArrayList<>();
    private final Map<String, Integer> seen = new HashMap<>(); // in how many facts a word is
    private final Map<String, String> names = new HashMap<>(); // of worlds, in small letters

    /** @param photos the words of NASA about a photo, by its id, or null */
    Facts(Worlds worlds, Missions missions, List<Life.Chapter> life, Function<String, String> photos) throws IOException {
        this.worlds = worlds;
        for (var w : worlds.all) {
            if (w.known() || !w.name().matches("S/.*")) {
                names.putIfAbsent(w.name().toLowerCase(), w.id());
            }
        }
        names.put("moon", "moon");
        names.put("halley", "halley");
        names.put("67p", "67p");
        for (String line : Worlds.lines("facts.txt")) {
            String[] f = line.split("\\|");
            add(f[0].equals("-") ? null : f[0], f[1], f[2]);
        }
        for (var w : worlds.all) {
            if (!w.story().isEmpty()) {
                add(w.id(), "Story of " + w.name(), w.story().replaceFirst("^(This is|This)\\b", w.name() + ": $1"));
            }
            if (w.radius() > 0 && w.parent() != null) {
                add(w.id(), "JPL, " + w.name(), numbers(w));
            }
            for (String id : w.photos()) {
                String text = photos.apply(id);
                if (text != null) {
                    text = text.replaceAll("https?://\\S+", "").replaceAll("\\s+", " ").strip();
                    add(w.id(), "NASA, photo " + id, w.name() + ". " + (text.length() > 600 ? text.substring(0, text.lastIndexOf(' ', 600)) + " …" : text));
                }
            }
        }
        var many = worlds.all.stream().filter(w -> w.planet() >= 0).sorted(Comparator.comparingLong((World w) -> -moons(w))).toList();
        add(many.getFirst().id(), "JPL, all moons", "%s has the most moons of all planets: %d. %s is second with %d.".formatted(many.get(0).name(), moons(many.get(0)), many.get(1).name(), moons(many.get(1))));
        for (var m : missions.all) {
            for (var c : m.chapters()) {
                add(c.behind() == null || c.behind().equals("sun") ? c.look().equals("craft") || c.look().equals("sun") ? null : c.look() : c.behind(), "Mission " + m.name() + ", " + c.when(), m.name() + " (" + m.who() + "): " + c.text());
            }
        }
        for (var c : life) {
            add("sun", c.id().equals("bang") || c.id().equals("first") ? "Life of the universe" : "Life of the Sun", c.title() + " (" + c.when() + "): " + c.text());
        }
    }

    private void add(String about, String from, String text) {
        var words = new HashMap<String, Integer>();
        var all = words(text);
        all.forEach(w -> words.merge(w, 1, Integer::sum));
        words.keySet().forEach(w -> seen.merge(w, 1, Integer::sum));
        entries.add(new Entry(new Fact(about, from, text), words, all.size()));
    }

    static List<String> words(String text) {
        return java.util.Arrays.stream(text.toLowerCase().replace('’', '\'').split("[^\\p{L}\\d']+")).filter(w -> !w.isEmpty() && !EMPTY.contains(w)).map(w -> SAME.containsKey(w) ? SAME.get(w) : stem(w)).toList();
    }

    private static String stem(String word) {
        String w = word.replaceFirst("'s?$", "");
        for (String end : new String[] {"ing", "ies", "ed", "es", "s", "e", "y"}) {
            if (w.length() - end.length() >= 3 && w.endsWith(end) && !w.endsWith("ss") && !w.endsWith("us")) {
                return w.substring(0, w.length() - end.length());
            }
        }
        return w;
    }

    /** Worlds that a text names, in this order. */
    List<String> named(String text) {
        var found = new LinkedHashSet<String>();
        String[] w = text.toLowerCase().replace('’', '\'').replaceAll("'s\\b", "").split("[^\\p{L}\\d]+");
        for (int i = 0; i < w.length; i++) {
            String id = names.get(w[i]);
            if (id != null && !(w[i].equals("moon") && i > 0 && Set.of("which", "what", "a", "every", "largest", "biggest", "smallest", "this", "only", "new", "small", "little", "tiny", "icy", "one", "coldest", "hottest", "whose", "each", "of").contains(w[i - 1]))) {
                found.add(id);
            }
        }
        return List.copyOf(found);
    }

    /** Whether it speaks of something from before. */
    static boolean points(String question) {
        return question.toLowerCase().matches(".*\\b(it|its|they|their|that one|this one|(on|to|go|get|live|lives|land|landed|walked|gone|been|flown) there)\\b.*");
    }

    /** The facts that fit best. @param before worlds of the last question and answer, for "and how big is it?" */
    List<Fact> find(String question, List<String> before, int most) {
        var asked = new HashSet<>(words(question));
        var about = named(question);
        var hints = about.isEmpty() && points(question) ? before : about;
        String small = question.toLowerCase().replaceAll("\\s+", " ");
        double usual = entries.stream().mapToInt(Entry::length).average().orElse(1);
        record Hit(Entry entry, double points) {
        }
        return entries.stream().map(e -> {
            double points = 0;
            for (String w : asked) {
                int n = e.words.getOrDefault(w, 0);
                if (n > 0) {
                    points += Math.log(1 + (entries.size() - seen.get(w) + 0.5) / (seen.get(w) + 0.5)) * n * 2.2 / (n + 1.2 * (0.25 + 0.75 * e.length / usual));
                }
            }
            if (e.fact.about != null && hints.contains(e.fact.about)) {
                points += e.fact.from.startsWith("NASA, photo") || e.fact.from.startsWith("Mission") || e.fact.from.startsWith("Life") ? 1.5 : 4;
            }
            var mission = e.fact.from.startsWith("Mission ") ? e.fact.from.substring(8, e.fact.from.indexOf(',')).toLowerCase() : null;
            if (mission != null && small.matches(".*\\b" + mission + "\\b.*")) {
                points += 4;
            }
            return new Hit(e, points);
        }).filter(h -> h.points > 1).sorted(Comparator.comparingDouble((Hit h) -> -h.points)).limit(most).map(h -> h.entry.fact).toList();
    }

    /** What a scale would show on another world, because small models are bad at this. @return null if nobody asks */
    Fact weight(String question, List<String> before) {
        var said = WEIGHT.matcher(question.toLowerCase());
        var named = new ArrayList<>(named(question));
        named.remove("earth");
        if (named.isEmpty()) {
            named.addAll(before);
        }
        var world = named.isEmpty() ? null : worlds.get(named.getFirst());
        if (world == null || world.mass() <= 0 || world.radius() <= 0 || !said.find()) {
            return null;
        }
        double weight = Double.parseDouble(said.group(1)), there = weight * world.mass() * 6.6743e-11 * 1e24 / Math.pow(world.radius() * 1000, 2) / 9.82;
        String unit = said.group(2).startsWith("k") ? "kg" : "pounds";
        return new Fact(world.id(), "JPL, " + world.name(), "Somebody who weighs %s %s on the Earth would weigh %s %s on %s.".formatted(said.group(1), unit, round(there), unit, world.name()));
    }

    private long moons(World planet) {
        return worlds.all.stream().filter(w -> w.parent() == planet).count();
    }

    private static String numbers(World w) {
        double r = w.radius() * 1000, m = w.mass() * 1e24;
        var orbit = w.planet() >= 0 ? Planets.orbit(w.planet(), Orbit.J2000) : w.orbit();
        double days = 2 * Math.PI / Math.abs(orbit.n());
        String text = "%s%s is %s km wide. It goes around %s in %s, at a mean distance of %s km.".formatted(w.name(), w.moon() ? ", a moon of " + w.parent().name() + "," : "", round(w.radius() * 2), w.moon() ? w.parent().name() : "the Sun", days > 730 ? round(days / 365.25) + " years" : days > 2 ? round(days) + " days" : round(days * 24) + " hours", round(orbit.a() * Orbit.AU));
        if (m > 0) {
            double g = 6.6743e-11 * m / (r * r);
            text += " Its gravity is %s m/s2, %s times that of the Earth.".formatted(round(g), round(g / 9.82));
        }
        if (w.day() != 0 && !w.moon()) {
            text += " It turns once in %s%s.".formatted(Math.abs(w.day()) > 48 ? round(Math.abs(w.day()) / 24) + " days" : round(Math.abs(w.day())) + " hours", w.day() < 0 ? ", backwards" : "");
        }
        return text;
    }

    static String round(double n) {
        double unit = n == 0 ? 1 : Math.pow(10, Math.floor(Math.log10(Math.abs(n))) - 2);
        double r = Math.round(n / unit) * unit;
        return String.format(Locale.ENGLISH, r >= 100 ? "%,.0f" : r >= 10 ? "%.1f" : r >= 0.01 ? "%.2f" : "%.4f", r).replaceFirst("\\.0+$", "");
    }

    /** The planets side by side, for every comparison. It is a part of the model's instructions. */
    String table() {
        var text = new StringBuilder("Planets, from the Sun outward: width, one year, one turn, gravity compared with the Earth, moons that JPL knows.\n");
        for (var w : worlds.all) {
            if (w.planet() >= 0) {
                double year = 2 * Math.PI / Planets.orbit(w.planet(), Orbit.J2000).n(), g = w.mass() * 6.6743e-11 * 1e24 / Math.pow(w.radius() * 1000, 2) / 9.82;
                text.append("%s: %s km, %s, %s, %s, %d\n".formatted(w.name(), round(w.radius() * 2), year > 730 ? round(year / 365.25) + " years" : round(year) + " days", Math.abs(w.day()) > 48 ? round(Math.abs(w.day()) / 24) + " days" : round(Math.abs(w.day())) + " hours", round(g), moons(w)));
            }
        }
        var moons = worlds.all.stream().filter(w -> w.moon() && w.radius() > 0).sorted(Comparator.comparingDouble((World w) -> -w.radius())).limit(8);
        return text.append("Pluto, a dwarf planet and not a planet, has 5 moons.\nThe Sun: 1,391,400 km wide, 333,000 times as heavy as the Earth.\nThe largest moons: ").append(String.join(", ", moons.map(w -> w.name() + " of " + w.parent().name() + " " + round(w.radius() * 2) + " km").toList())).append(".").toString();
    }

    /** Where something is at this moment. @param id of a world or a spacecraft @param at how to get there, from the Sun, in AU */
    static Fact now(String id, String name, double[] at, double[] earth, String day) {
        double sun = Flight.length(at) * Orbit.AU, home = Flight.length(new double[] {at[0] - earth[0], at[1] - earth[1], at[2] - earth[2]}) * Orbit.AU, light = home / 299792.458;
        return new Fact(id, "JPL, position now", "Right now, on %s, %s is %s km from the Earth and %s km from the Sun. Light and radio need %s from there to the Earth.".formatted(day, name, big(home), big(sun), light < 90 ? "%.1f seconds".formatted(light) : light < 5400 ? "%.0f minutes".formatted(light / 60) : "%.1f hours".formatted(light / 3600)));
    }

    private static String big(double km) {
        return km > 1e9 ? round(km / 1e9) + " billion" : km > 1e6 ? round(km / 1e6) + " million" : round(km);
    }
}
