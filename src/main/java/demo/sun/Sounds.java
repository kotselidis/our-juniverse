package demo.sun;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/** How English words sound, for what the narrator says freely. The dictionary and most rules come from Misaki, which the voice was trained with. */
final class Sounds {

    /** @param end how it sounds before a pause, or the same */
    private record Word(String sound, String end) {
    }

    private static final String VOWELS = "AIOQWYaiuæɑɒɔəɛɜɪʊʌᵻ", BEFORE_T = "AIOWYiuæɑəɛɪɹʊʌ";
    private static final int BREATH = 190; // sounds that are said without a pause
    private static final Pattern PIECE = Pattern.compile("[\\p{L}]+(?:'\\p{L}+)*'?|[.,!?;:—…]|\\S");
    private static final String[] ONES = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ");
    private static final String[] TENS = "zero ten twenty thirty forty fifty sixty seventy eighty ninety".split(" ");
    private static final Map<String, String> ORDINALS = Map.of("one", "first", "two", "second", "three", "third", "five", "fifth", "eight", "eighth", "nine", "ninth", "twelve", "twelfth");
    /** Names that the dictionary does not know. The same as in scripts/speak.py, and some more. */
    private static final Map<String, String> NAMES = Map.ofEntries(Map.entry("neil", "nˈil"), Map.entry("armstrong", "ˈɑɹmstɹˌɔŋ"), Map.entry("conrad", "kˈɑnɹæd"), Map.entry("gordon", "ɡˈɔɹdᵊn"), Map.entry("shepard", "ʃˈɛpəɹd"), Map.entry("mauro", "mˈWɹO"), Map.entry("irwin", "ˈɜɹwɪn"), Map.entry("hadley", "hˈædli"), Map.entry("mattingly", "mˈæTɪŋli"), Map.entry("cernan", "sˈɜɹnən"), Map.entry("ronald", "ɹˈɑnᵊld"), Map.entry("evans", "ˈɛvənz"), Map.entry("schmitt", "ʃmˈɪt"),
            Map.entry("cassini", "kəsˈini"), Map.entry("huygens", "hˈIɡənz"), Map.entry("halley", "hˈæli"), Map.entry("herschel", "hˈɜɹʃəl"), Map.entry("bennu", "bˈɛnu"),
            Map.entry("chasma", "kˈæzmə"), Map.entry("haumea", "hWmˈAə"), Map.entry("makemake", "mˌɑkAmˈɑkA"), Map.entry("arrokoth", "ˈæɹəkˌɑθ"), Map.entry("philae", "fˈIli"), Map.entry("nasa", "nˈæsə"), Map.entry("esa", "ˈisə"), Map.entry("soho", "sˈOhˌO"),
            Map.entry("osiris", "OsˈIɹᵻs"), Map.entry("rex", "ɹˈɛks"), Map.entry("churyumov", "ʧuɹjˈumɔf"), Map.entry("gerasimenko", "ɡˌɛɹəsᵻmˈɛŋkO"));

    private final Map<String, Word> words = new HashMap<>(400_000);

    Sounds() {
        try (var in = new BufferedReader(new InputStreamReader(new GZIPInputStream(Sounds.class.getResourceAsStream("/data/sounds.txt.gz")), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null;) {
                String[] w = line.split("\t");
                words.put(w[0], new Word(w[1], w.length > 2 ? w[2] : w[1]));
            }
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        for (String known : List.copyOf(words.keySet())) { // at the beginning of a sentence too, and the other way round
            String small = known.toLowerCase(), big = known.substring(0, 1).toUpperCase() + small.substring(1);
            if (known.length() > 1 && known.equals(small)) {
                words.putIfAbsent(big, words.get(known));
            } else if (known.length() > 1 && known.equals(big)) {
                words.putIfAbsent(small, words.get(known));
            }
        }
    }

    /** @return how it sounds, one breath after the other */
    List<String> breaths(String text) {
        var all = new ArrayList<String>();
        var breath = new StringBuilder();
        for (String sentence : plain(text).split("(?<=[.!?]) +")) {
            String sound = sentence(sentence);
            if (!breath.isEmpty() && breath.length() + sound.length() > BREATH) {
                all.add(breath.toString());
                breath.setLength(0);
            }
            breath.append(breath.isEmpty() ? "" : " ").append(sound, 0, Math.min(sound.length(), 480)); // the network can take 510
        }
        if (!breath.isEmpty()) {
            all.add(breath.toString());
        }
        return all;
    }

    private String sentence(String text) {
        var pieces = PIECE.matcher(text).results().toList();
        var said = new String[pieces.size()];
        String next = ""; // what comes after it, empty for a pause
        for (int i = said.length - 1; i >= 0; i--) {
            String word = pieces.get(i).group();
            boolean mark = !Character.isLetter(word.charAt(0));
            said[i] = mark ? ".,!?;:—…".contains(word) ? word : "" : word(word, next, i + 1 < said.length ? pieces.get(i + 1).group() : "");
            if (!said[i].isEmpty()) {
                next = mark ? "" : said[i];
            }
        }
        var line = new StringBuilder();
        for (int i = 0; i < said.length; i++) {
            boolean gap = i > 0 && pieces.get(i).start() > pieces.get(i - 1).end();
            line.append(gap && !line.isEmpty() && line.charAt(line.length() - 1) != ' ' && !said[i].isEmpty() ? " " : "").append(said[i]);
        }
        return line.toString().strip();
    }

    private String word(String word, String next, String follows) {
        boolean pause = next.isEmpty(), vowel = !pause && next.chars().filter(c -> c != 'ˈ' && c != 'ˌ').limit(1).anyMatch(c -> VOWELS.indexOf(c) >= 0 || c == 'ɐ');
        String small = word.toLowerCase();
        switch (small) {
            case "a": return "ɐ";
            case "an": return "ɐn";
            case "i": return "ˌI";
            case "the": return vowel ? "ði" : "ðə";
            case "to": return pause ? "tˈu" : vowel ? "tʊ" : "tə";
            case "in": return pause ? "ˈɪn" : "ɪn";
            case "used": if (follows.equals("to")) {
                return "jˈust";
            }
            default:
        }
        String sound = known(word, pause);
        if (sound == null) {
            sound = ending(small, pause);
        }
        if (sound == null && word.length() < 6 && word.equals(word.toUpperCase())) {
            sound = letters(word);
        }
        if (sound == null) {
            sound = guess(small);
        }
        return !word.equals(small) && !sound.contains("ˈ") && !sound.contains("ˌ") ? stressed(sound, 'ˌ') : sound;
    }

    private String known(String word, boolean pause) {
        String name = NAMES.get(word.toLowerCase());
        if (name != null) {
            return name;
        }
        var found = words.get(word);
        if (found == null) {
            found = words.get(word.toLowerCase());
        }
        return found == null ? null : pause ? found.end : found.sound;
    }

    /** -s, -ed and -ing. */
    private String ending(String word, boolean pause) {
        String stem = null;
        if (word.endsWith("s") && word.length() > 2) {
            stem = word.endsWith("s'") ? known(word.substring(0, word.length() - 1), pause) : null;
            if (stem != null) {
                return stem;
            }
            for (String base : new String[] {word.replaceFirst("'?s'?$", ""), word.replaceFirst("ies$", "y"), word.replaceFirst("es$", "")}) {
                stem = stem == null && !base.equals(word) ? known(base, pause) : stem;
            }
            if (stem != null) {
                char last = stem.charAt(stem.length() - 1);
                return stem + ("ptkfθ".indexOf(last) >= 0 ? "s" : "szʃʒʧʤ".indexOf(last) >= 0 ? "ᵻz" : "z");
            }
            if (word.endsWith("'s")) {
                stem = guess(word.substring(0, word.length() - 2));
                return stem + "z";
            }
        } else if (word.endsWith("ed") && word.length() > 4) {
            stem = base(word.substring(0, word.length() - 2), pause);
            if (stem != null) {
                char last = stem.charAt(stem.length() - 1);
                return "pkfθʃsʧ".indexOf(last) >= 0 ? stem + "t" : last == 'd' ? stem + "ᵻd" : last == 't' || last == 'T' ? soft(stem) + "ᵻd" : stem + "d";
            }
        } else if (word.endsWith("ing") && word.length() > 5) {
            stem = base(word.substring(0, word.length() - 3), pause);
            return stem == null ? null : soft(stem) + "ɪŋ";
        }
        return null;
    }

    private String base(String cut, boolean pause) {
        String stem = known(cut, pause);
        stem = stem == null ? known(cut + "e", pause) : stem;
        int n = cut.length();
        return stem == null && n > 3 && cut.charAt(n - 1) == cut.charAt(n - 2) ? known(cut.substring(0, n - 1), pause) : stem;
    }

    /** Americans say the T of "sitting" nearly like a D. */
    private static String soft(String stem) {
        int n = stem.length();
        return n > 1 && stem.charAt(n - 1) == 't' && BEFORE_T.indexOf(stem.charAt(n - 2)) >= 0 ? stem.substring(0, n - 1) + "T" : stem;
    }

    private String letters(String word) {
        var all = new StringBuilder();
        for (char c : word.toUpperCase().toCharArray()) {
            var letter = words.get(String.valueOf(c));
            all.append(letter == null ? "" : letter.sound.replace("ˈ", "ˌ"));
        }
        int last = all.lastIndexOf("ˌ");
        return last < 0 ? all.toString() : all.replace(last, last + 1, "ˈ").toString();
    }

    private static final String[][] SPELLED = {{"tion", "ʃən"}, {"sch", "sk"}, {"igh", "I"}, {"ch", "k"}, {"sh", "ʃ"}, {"th", "θ"}, {"ph", "f"}, {"ck", "k"}, {"qu", "kw"}, {"ng", "ŋ"}, {"gh", "ɡ"}, {"wh", "w"}, {"ee", "i"}, {"ea", "i"}, {"oo", "u"}, {"ou", "W"}, {"ow", "O"},
        {"ai", "A"}, {"ay", "A"}, {"ei", "A"}, {"ey", "A"}, {"ae", "i"}, {"oi", "Y"}, {"oy", "Y"}, {"au", "ɔ"}, {"aw", "ɔ"}, {"ar", "ɑɹ"}, {"er", "əɹ"}, {"ir", "ɪɹ"}, {"or", "ɔɹ"}, {"ur", "ɜɹ"}, {"ce", "sɛ"}, {"ci", "sɪ"}, {"a", "ɑ"}, {"b", "b"}, {"c", "k"},
        {"d", "d"}, {"e", "ɛ"}, {"f", "f"}, {"g", "ɡ"}, {"h", "h"}, {"i", "ɪ"}, {"j", "ʤ"}, {"k", "k"}, {"l", "l"}, {"m", "m"}, {"n", "n"}, {"o", "O"}, {"p", "p"}, {"q", "k"}, {"r", "ɹ"}, {"s", "s"}, {"t", "t"}, {"u", "u"}, {"v", "v"}, {"w", "w"}, {"x", "ks"}, {"y", "i"}, {"z", "z"}};

    /** For names of small moons, which come from all languages: as it is written, and strongest at the last vowel but one. */
    static String guess(String word) {
        String rest = java.text.Normalizer.normalize(word.toLowerCase(), java.text.Normalizer.Form.NFD).replaceAll("[^a-z]", "").replaceAll("([b-df-hj-np-tv-z])\\1", "$1");
        rest = rest.length() > 4 ? rest.replaceFirst("(?<=[^aeiou])e$", "") : rest;
        var sound = new StringBuilder();
        var vowels = new ArrayList<Integer>();
        while (!rest.isEmpty()) {
            for (String[] s : SPELLED) {
                if (rest.startsWith(s[0])) {
                    for (int i = 0; i < s[1].length(); i++) {
                        if (VOWELS.indexOf(s[1].charAt(i)) >= 0) {
                            vowels.add(sound.length() + i);
                        }
                    }
                    sound.append(s[1]);
                    rest = rest.substring(s[0].length());
                    break;
                }
            }
        }
        if (!vowels.isEmpty()) {
            if (vowels.size() > 1 && vowels.getLast() == sound.length() - 1 && sound.charAt(sound.length() - 1) == 'ɑ') {
                sound.setCharAt(sound.length() - 1, 'ə');
            }
            sound.insert(vowels.get(Math.max(0, vowels.size() - 2)), "ˈ");
        }
        return sound.toString();
    }

    private static String stressed(String sound, char how) {
        for (int i = 0; i < sound.length(); i++) {
            if (VOWELS.indexOf(sound.charAt(i)) >= 0) {
                return sound.substring(0, i) + how + sound.substring(i);
            }
        }
        return sound;
    }

    // ---- numbers

    private static final String[][] UNITS = {{"km/h", "kilometers per hour"}, {"km/s", "kilometers per second"}, {"m/s2", "meters per second squared"}, {"m/s²", "meters per second squared"}, {"km", "kilometers"}, {"cm", "centimeters"}, {"mm", "millimeters"}, {"kg", "kilograms"},
        {"°C", "degrees Celsius"}, {"° C", "degrees Celsius"}, {"°F", "degrees Fahrenheit"}, {"°", "degrees"}, {"%", "percent"}, {"AU", "astronomical units"}, {"K", "kelvin"}, {"m", "meters"}};
    private static final Pattern NUMBER = Pattern.compile("([-−])?(?<![\\p{L}\\d])(\\d{1,3}(?:,\\d{3})+|\\d+)(\\.\\d+)?(st|nd|rd|th|s)?(?![\\p{L}\\d])");

    /** Without digits and signs. */
    static String plain(String text) {
        String t = text.replace('’', '\'').replace('‘', '\'').replaceAll("[“”\"*_#`()\\[\\]]", "").replaceAll("\\s+", " ").replaceAll("(?<=\\d) ?[–-] ?(?=\\d)", " to ").replaceAll(" [–-] ", " — ").replace("–", " — ").replace("&", " and ").replace("~", "about ").replace("67P", "sixty seven P");
        for (String[] unit : UNITS) {
            t = t.replaceAll("(?<=\\d) ?" + Pattern.quote(unit[0]) + "(?![\\p{L}\\d/])", " " + unit[1]);
        }
        t = t.replaceAll("\\b1 (kilometer|meter|centimeter|kilogram|degree|astronomical unit)s\\b", "1 $1");
        t = NUMBER.matcher(t).replaceAll(m -> {
            String digits = m.group(2).replace(",", ""), more = m.group(4) == null ? "" : m.group(4);
            boolean year = m.group(3) == null && m.group(1) == null && !m.group(2).contains(",") && digits.length() == 4 && digits.compareTo("1100") >= 0 && digits.compareTo("2100") < 0;
            String said = digits.length() > 15 ? String.join(" ", digits.chars().mapToObj(c -> ONES[c - '0']).toList()) : year ? year(Integer.parseInt(digits)) : count(Long.parseLong(digits));
            if (m.group(3) != null) {
                said += " point " + String.join(" ", m.group(3).substring(1).chars().mapToObj(c -> ONES[c - '0']).toList());
            }
            if (more.equals("s")) {
                said = said.endsWith("y") ? said.substring(0, said.length() - 1) + "ies" : said + "s";
            } else if (!more.isEmpty()) {
                int cut = said.lastIndexOf(' ') + 1;
                String last = said.substring(cut);
                said = said.substring(0, cut) + ORDINALS.getOrDefault(last, last.endsWith("y") ? last.substring(0, last.length() - 1) + "ieth" : last + "th");
            }
            return (m.group(1) == null ? "" : "minus ") + said;
        });
        return t.replaceAll("(?<=\\p{L})[-/](?=\\p{L})", " ").strip();
    }

    private static String year(int year) {
        int high = year / 100, low = year % 100;
        return year / 10 == 200 ? count(year) : count(high) + (low == 0 ? " hundred" : low < 10 ? " oh " + ONES[low] : " " + count(low));
    }

    static String count(long n) {
        if (n < 20) {
            return ONES[(int) n];
        }
        if (n < 100) {
            return TENS[(int) n / 10] + (n % 10 == 0 ? "" : " " + ONES[(int) n % 10]);
        }
        if (n < 1000) {
            return ONES[(int) n / 100] + " hundred" + (n % 100 == 0 ? "" : " " + count(n % 100));
        }
        long size = 1000;
        String[] names = {"thousand", "million", "billion", "trillion"};
        int i = 0;
        while (i < 3 && n / size >= 1000) {
            size *= 1000;
            i++;
        }
        return count(n / size) + " " + names[i] + (n % size == 0 ? "" : " " + count(n % size));
    }
}
