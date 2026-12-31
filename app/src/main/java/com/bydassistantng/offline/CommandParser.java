package com.bydassistantng.offline;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns what was said (Iraqi or standard Arabic, as the recogniser wrote it) into things to do, with nothing but word lists: no
 * internet, no key, no model. It knows words by their stem and forgives one wrong letter in a long word, because the recogniser
 * spells the dialect its own way. What it does not understand it returns nothing for; it never guesses at the car.
 */
public final class CommandParser {
    public enum Kind { CALL, TEMP_STEP, FAN_STEP, VOLUME_STEP, DRIVE_MODE, READ, APP, TIME, DATE, VOICE, END, SAY }

    public static final class Cmd {
        public final Kind kind;
        /** CALL: the function. READ: what is asked. APP, DRIVE_MODE: the name. SAY: nothing. */
        public final String name;
        public final Map<String, String> args = new LinkedHashMap<>();
        public final int step;
        /** What to say when it is done (or, for SAY, all there is to it). */
        public final String say;

        Cmd(Kind kind, String name, int step, String say) { this.kind = kind; this.name = name; this.step = step; this.say = say; }
        Cmd with(String k, String v) { args.put(k, v); return this; }

        @Override public String toString() {
            return kind + (name.isEmpty() ? "" : " " + name) + (args.isEmpty() ? "" : args.toString()) + (step == 0 ? "" : " " + step);
        }
    }

    private CommandParser() {}

    private static Set<String> set(String words) { return new HashSet<>(Arrays.asList(words.split(" "))); }

    private static final Set<String> ON = set("شغل شغلي شغله شغلها شغلو تشغيل اشتغل افتح افتحي افتحه افتحها فتح فتحلي افتحلي ولع اشعل شعل فعل دور علق");
    private static final Set<String> OFF = set("اطفي اطفا اطفاي طفي طفيه طفيها طف طفا اطفيه اطفيها اطف اطفيلي طفيلي اطفاء اغلق اغلقي اغلقه غلق اغلاق سد سده سدها سدي سكر سكره "
            + "وقف اوقف وقفه وقفها ايقاف بند قفل اقفل الغي الغ عطل فصل اقطع");
    private static final Set<String> UP = set("ارفع رفع ارفعي ارفعها ارفعه زيد زيدي زيدها زود زد زياده علي عليها علو صعد صعدي صعدها اصعد قوي كبر كثر اقوي");
    private static final Set<String> DOWN = set("نزل نزلي نزلها نزله انزل خفض اخفض اخفضي خفضها خفف قلل قللي قللها نقص انقص نصي نصيه نصيها نسي وطي وطيها هدي قصر صغر اقل");
    private static final Set<String> PUT = set("خلي خليها خليه حط حطها حطه اضبط ضبط اجعل سوي سويها حول غير بدل ريد اريد");
    private static final Set<String> STOP = set("وقف اوقف وقفه وقفها توقف ستوب");

    private static final Map<String, String[]> APPS = new LinkedHashMap<>();
    private static void app(String said, String... names) { for (String w : said.split("\\|")) APPS.put(w, names); }
    static {
        app("ويز|وايز|ويس", "Waze"); app("يوتيوب|اليوتيوب|يوتوب", "YouTube"); app("خرائط|خرايط|خراءط|قوقل ماب|جوجل ماب|كوكل ماب|ماب", "Maps", "Google Maps", "خرائط");
        app("سبوتيفاي|سبوتفاي", "Spotify"); app("واتساب|واتس|واتس اب", "WhatsApp"); app("تلغرام|تليغرام|تلكرام", "Telegram");
        app("كاميرا|كامره|كاميره", "Camera", "الكاميرا"); app("اعدادات|ضبط السياره", "Settings", "الإعدادات"); app("راديو", "Radio", "الراديو");
        app("متصفح|كروم", "Chrome", "Browser", "المتصفح"); app("نتفلكس|نتفليكس", "Netflix"); app("تيك توك|تيكتوك", "TikTok");
        app("انستغرام|انستكرام|انستا", "Instagram"); app("فيسبوك|فيس بوك|فيس", "Facebook"); app("شاهد", "Shahid"); app("انغامي", "Anghami");
        app("بلوتوث", "Bluetooth"); app("متجر", "Play Store", "App Store"); app("قران|قرءان", "Quran", "القرآن"); app("معرض|صور", "Gallery", "المعرض");
        app("عماد بي واي دي|بي واي دي عماد|بي واي دي الموصل|الموصل بلس|واجهه|واجهتنا", "عماد بي واي دي");
    }

    private static final String[][] COLORS = {
            {"احمر حمراء حمره", "red", "أحمر"}, {"اخضر خضراء خضره", "green", "أخضر"}, {"ازرق زرقاء زركه ازرك", "blue", "أزرق"}, {"سمايي سماوي", "sky_blue", "سماوي"},
            {"اصفر صفراء صفره", "yellow", "أصفر"}, {"برتقالي", "orange", "برتقالي"}, {"بنفسجي", "purple", "بنفسجي"}, {"وردي زهري", "pink", "وردي"},
            {"ابيض بيضاء بيضه", "cold_white", "أبيض"}, {"ذهبي", "gold", "ذهبي"}, {"تركوازي شذري", "cyan", "شذري"},
    };

    // ------------------------------------------------------------------ words

    /** One spelling for everything: no marks, one alef, ya for its look-alikes, ha for ta marbuta, western digits. */
    public static String normalize(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : (s == null ? "" : s).toLowerCase().toCharArray()) {
            if (c >= 0x064B && c <= 0x065F || c == 0x0640 || c == 0x0670) continue;
            if (c == 'أ' || c == 'إ' || c == 'آ' || c == 'ٱ') c = 'ا';
            else if (c == 'ى' || c == 'ئ') c = 'ي';
            else if (c == 'ة') c = 'ه';
            else if (c == 'ؤ') c = 'و';
            else if (c == 'گ') c = 'ك';
            else if (c == 'چ') c = 'ج';
            else if (c == 'پ') c = 'ب';
            else if (c == 'ڤ') c = 'ف';
            else if (c >= '٠' && c <= '٩') c = (char) ('0' + c - '٠');
            b.append(Character.isLetterOrDigit(c) ? c : ' ');
        }
        return b.toString().trim().replaceAll("\\s+", " ");
    }

    /** The word without the article and the small words written onto it. */
    static String stem(String t) {
        for (String p : new String[]{"وبال", "وال", "بال", "فال", "كال", "عال", "ولل", "لل", "ال"}) {
            if (t.startsWith(p) && t.length() - p.length() >= 3) return t.substring(p.length());
        }
        return t;
    }

    private static boolean close(String said, String word) {
        if (said.equals(word)) return true;
        // "ثلاثة" is a number, not a misspelt "ثلاجة".
        if (in(UNITS, said) >= 0 || in(TENS, said) >= 0) return false;
        int longest = Math.max(said.length(), word.length());
        if (Math.min(said.length(), word.length()) < 5 || Math.abs(said.length() - word.length()) > 1) return false;
        int d = distance(said, word);
        return d <= (longest >= 8 ? 2 : 1);
    }

    private static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        for (int j = 0; j < prev.length; j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int[] cur = new int[b.length() + 1];
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) cur[j] = Math.min(Math.min(prev[j], cur[j - 1]) + 1, prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            prev = cur;
        }
        return prev[b.length()];
    }

    private static final String[] NOT = {"ليس وليس مو ومو موش مش ومش لا ولا بدل"};

    /** One part of what was said: a verb and what it is about. */
    private static final class Clause {
        final List<String> words = new ArrayList<>();   // as said
        final List<String> stems = new ArrayList<>();
        boolean on, off, up, down, put, stop;

        void add(String t) {
            words.add(t);
            stems.add(stem(t));
            String v = verb(t);
            // "على" is written like "علّي" (turn up): it is the verb only at the start.
            if (v.equals("علي") && words.size() > 1) return;
            on |= ON.contains(v); off |= OFF.contains(v); up |= UP.contains(v); down |= DOWN.contains(v); put |= PUT.contains(v); stop |= STOP.contains(v);
        }

        boolean has(String... wanted) {
            for (String list : wanted) for (String w : list.split(" ")) for (String s : stems) {
                if (close(s, w) || (s.startsWith("و") && s.length() > 3 && close(s.substring(1), w))) return true;
            }
            return false;
        }

        /** Where one of [list] is said and wanted ("مو", "ليس" before it: not wanted), or -1. */
        int at(String list) {
            for (int i = 0; i < stems.size(); i++) {
                if (i > 0 && in(NOT, words.get(i - 1)) >= 0) continue;
                for (String w : list.split(" ")) if (stems.get(i).equals(w)) return i;
            }
            return -1;
        }

        boolean acts() { return on || off || up || down || put; }
        String text() { return String.join(" ", words); }
    }

    private static String verb(String t) {
        if (isVerb(t)) return t;
        return t.length() > 3 && (t.startsWith("و") || t.startsWith("ف")) && isVerb(t.substring(1)) ? t.substring(1) : t;
    }

    private static boolean isVerb(String t) { return ON.contains(t) || OFF.contains(t) || UP.contains(t) || DOWN.contains(t) || PUT.contains(t); }

    private static List<Clause> clauses(String text) {
        List<Clause> out = new ArrayList<>();
        Clause c = new Clause();
        for (String t : normalize(text).split(" ")) {
            if (t.isEmpty()) continue;
            boolean joiner = t.equals("ثم") || t.equals("بعدين") || t.equals("وبعدين") || t.equals("وبعدها");
            boolean verbWithAnd = t.startsWith("و") && !isVerb(t) && isVerb(verb(t));
            boolean second = isVerb(t) && c.acts() && c.words.size() >= 2 && !PUT.contains(t) && !t.equals("علي") && !t.equals("اقل");
            if ((joiner || verbWithAnd || second) && !c.words.isEmpty()) { out.add(c); c = new Clause(); }
            if (!joiner) c.add(t);
        }
        if (!c.words.isEmpty()) out.add(c);
        return out;
    }

    // ------------------------------------------------------------------ numbers

    private static final String[] UNITS = {"صفر", "واحد وحده", "اثنين اثنان ثنين", "ثلاثه ثلاث تلاثه", "اربعه اربع", "خمسه خمس", "سته ست", "سبعه سبع", "ثمانيه ثمان ثمنيه ثماني", "تسعه تسع", "عشره عشر"};
    private static final String[] TEENS = {"احدعش احدي", "اثنعش اثنا", "ثلطعش", "اربعطعش", "خمسطعش", "سطعش", "سبعطعش", "ثمنطعش", "تسعطعش"};
    private static final String[] TENS = {"عشرين عشرون", "ثلاثين ثلاثون", "اربعين اربعون", "خمسين خمسون", "ستين ستون", "سبعين سبعون", "ثمانين ثمانون", "تسعين تسعون"};

    private static int in(String[] table, String w) {
        for (int i = 0; i < table.length; i++) for (String x : table[i].split(" ")) if (x.equals(w)) return i;
        return -1;
    }

    /** The first number said, or -1. */
    static int number(List<String> words) {
        int unit = -1;
        for (int i = 0; i < words.size(); i++) {
            String w = stem(words.get(i));
            if (w.matches("\\d{1,3}")) return Integer.parseInt(w);
            String bare = w.startsWith("و") && w.length() > 3 && in(UNITS, w) < 0 ? w.substring(1) : w;
            if (bare.startsWith("ب") && bare.length() > 4 && in(TENS, bare.substring(1)) >= 0) bare = bare.substring(1);
            int tens = in(TENS, bare);
            if (tens >= 0) return (tens + 2) * 10 + Math.max(0, unit);
            int teen = in(TEENS, bare);
            if (teen >= 0) return 11 + teen;
            if (bare.equals("ميه") || bare.equals("مايه") || bare.equals("مءه")) { if (unit < 0) return 100; }
            if (unit >= 0) {
                // "خمسة عشر"
                if (bare.equals("عشر") && unit < 10) return 10 + unit;
                return unit;
            }
            unit = in(UNITS, bare);
        }
        return unit;
    }

    // ------------------------------------------------------------------ meaning

    public static List<Cmd> parse(String said) {
        List<Cmd> out = new ArrayList<>();
        Clause before = null;
        for (Clause c : clauses(said)) {
            // "شغل المكيف والإنارة": a part without a verb of its own takes the one before it.
            if (!c.acts() && before != null) { c.on = before.on; c.off = before.off; c.up = before.up; c.down = before.down; }
            clause(c, out);
            before = c;
        }
        return out;
    }

    /** What people say to the car, for finding the nearest when the words themselves did not make sense. */
    private static final String[] PHRASES = ("شغل المكيف|طفي المكيف|شغل التبريد|طفي التبريد|شغل التدفئة|طفي التدفئة|ارفع الحرارة|نزل الحرارة|خفض الحرارة|زيد المروحة|قلل المروحة|"
            + "الهواء على الوجه|الهواء على الرجلين|افتح شباك السائق|سد شباك السائق|افتح شباك الراكب|سد شباك الراكب|افتح الشبابيك|سد الشبابيك|افتح كل الشبابيك|اغلق كل الشبابيك|"
            + "افتح الجام|سد الجام|افتح الستارة|سد الستارة|افتح الشمسية|سد الشمسية|افتح الصندوق|سد الصندوق|افتح الدبة|سد الدبة|شغل الانارة الداخلية|طفي الانارة الداخلية|"
            + "ازالة الضباب الامامي|ازالة الضباب الخلفي|رفع الضباب|طفي الضباب|شغل تدفئة المقعد|طفي تدفئة المقعد|شغل تبريد المقعد|علي الصوت|نصي الصوت|نزل الصوت|اكتم الصوت|"
            + "شغل الموسيقى|وقف الموسيقى|وقف الاغنية|الاغنية التالية|الاغنية السابقة|وضع رياضي|وضع اقتصادي|وضع عادي|شكد البطارية|شكد البنزين|شكد السرعة|ضغط التايرات|"
            + "درجة الحرارة برا|كم الساعة|افتح ويز|افتح يوتيوب|افتح الخرائط|شكد تمشي السيارة").split("\\|");

    /**
     * The known phrase nearest to [said], when it is near enough and no phrase that means something else is about as near; else null.
     * Only for when [parse] found nothing.
     */
    public static String nearest(String said) {
        String s = normalize(said).replace(" ", "");
        if (s.length() < 5 || s.contains("سعر")) return null;
        double best = 0, other = 0;
        String phrase = null, meaning = "";
        for (String p : PHRASES) {
            String n = normalize(p).replace(" ", "");
            double score = 1 - distance(s, n) / (double) Math.max(s.length(), n.length());
            String m = parse(p).toString();
            if (score > best) {
                if (!m.equals(meaning)) other = best;
                best = score; phrase = p; meaning = m;
            } else if (score > other && !m.equals(meaning)) other = score;
        }
        if (best < 0.70 || best - other < 0.08) return null;
        // What moves (glass, the blind, the boot) is never moved on a guess: the verb itself must have been understood.
        boolean moves = meaning.contains("window") || meaning.contains("trunk") || meaning.contains("sunshade");
        if (moves) for (Clause c : clauses(said)) if (!c.acts()) return null;
        return phrase;
    }

    /** What a thing named without saying what to do with it could mean: true when "switch it on" and "switch it off" both make sense. */
    public static boolean needsVerb(String said) {
        for (Clause c : clauses(said)) if (c.acts()) return false;
        return parse(said).isEmpty() && !parse("شغل " + said).isEmpty() && !parse("طفي " + said).isEmpty() && parse("شغل " + said).get(0).kind == Kind.CALL;
    }

    /** Whether all that was said is on or off ("شغله"), as the answer to a question about the thing named before. */
    public static String onlyVerb(String said) {
        String[] t = normalize(said).split(" ");
        if (t.length > 2) return null;
        for (String w : t) { if (OFF.contains(w)) return "طفي"; if (ON.contains(w)) return "شغل"; }
        return null;
    }

    private static Cmd call(String fn, String say) { return new Cmd(Kind.CALL, fn, 0, say); }
    private static Cmd set(String fn, String setting, String value, String say) { return call(fn, say).with("setting", setting).with("value", value); }
    private static Cmd say(String text) { return new Cmd(Kind.SAY, "", 0, text); }

    private static void clause(Clause c, List<Cmd> out) {
        int n = number(c.words);
        boolean ask = c.has("شكد شكم شقد كم كيف شلون شنو ما ماهي هل اقرا كول قول جم ايش بيش");
        boolean most = c.has("اقصي اعلي ماكس كامل الاخير اخر");
        boolean least = c.has("ادني اقل اضعف");

        if (!c.acts() && c.words.size() <= 3 && c.has("شكرا مشكور خلص كافي انتهي باي سلامات تسلم")) { out.add(new Cmd(Kind.END, "", 0, "")); return; }
        if (c.has("ساعه وقت") && (ask || !c.acts())) { out.add(new Cmd(Kind.TIME, "", 0, "")); return; }
        if (c.has("تاريخ") && (ask || !c.acts())) { out.add(new Cmd(Kind.DATE, "", 0, "")); return; }

        // The assistant's own voice: "اجعل صوتك أنثى وليس ذكر" (what comes after "وليس" is what is not wanted).
        int woman = c.at("انثي انثوي نسايي مراه بنت بنيه امراه"), man = c.at("ذكر رجل رجالي ذكوري ولد");
        if (c.has("صوت صوتك") && (woman >= 0 || man >= 0)) {
            boolean female = man < 0 || (woman >= 0 && woman < man);
            out.add(new Cmd(Kind.VOICE, female ? "female" : "male", 0, ""));
            return;
        }

        if (navigation(c, out)) return;
        if (seats(c, out)) return;

        // --- drive mode
        if (c.has("وضع مود قياده طور") || c.has("ايكو سبورت نورمال")) {
            String[][] modes = {{"ايكو اقتصادي اقتصاديه توفير", "eco"}, {"سبورت رياضي رياضيه", "sport"}, {"نورمال عادي عاديه طبيعي", "normal"}};
            for (String[] m : modes) if (c.has(m[0])) { out.add(new Cmd(Kind.DRIVE_MODE, m[1], 0, "")); return; }
            if (ask && c.has("قياده")) { out.add(new Cmd(Kind.READ, "mode", 0, "")); return; }
        }

        // --- questions about the car (before the controls: "شكد الحرارة برا")
        boolean outside = c.has("برا بره خارج خارجيه خارجي جو طقس");
        if (c.has("تاير تايرات اطار اطارات عجلات عجل") || c.has("ضغط")) { out.add(new Cmd(Kind.READ, "tyres", 0, "")); return; }
        if (c.has("طقس جو") || (outside && c.has("حراره درجه برد"))) { out.add(new Cmd(Kind.READ, "outside", 0, "")); return; }
        if (!c.on && !c.off && !c.up && !c.down) {
            if (c.has("سعر")) return;
            if (c.has("بطاريه شحن شحنه باتري")) { out.add(new Cmd(Kind.READ, "battery", 0, "")); return; }
            if (c.has("بنزين وقود بانزين كاز")) { out.add(new Cmd(Kind.READ, "fuel", 0, "")); return; }
            if (c.has("مدي مسافه") || (ask && c.has("تمشي يمشي امشي نمشي"))) { out.add(new Cmd(Kind.READ, "range", 0, "")); return; }
            if (c.has("سرعه سرعتي") && !c.has("مروحه مروحيه")) { out.add(new Cmd(Kind.READ, "speed", 0, "")); return; }
            if (c.has("عداد ماشيه كيلومترات")) { out.add(new Cmd(Kind.READ, "odometer", 0, "")); return; }
            if (ask && n < 0 && c.has("حراره") && c.has("داخل جوه جوا سياره")) { out.add(new Cmd(Kind.READ, "inside", 0, "")); return; }
        }

        if (c.has("سعر اسعار")) return;
        // Just a colour: the answer to "which colour?".
        if (c.words.size() <= 2 && !c.on && !c.off) for (String[] x : COLORS) if (c.has(x[0])) { out.add(set("ambient", "color", x[1], "لون الإضاءة المحيطة " + x[2])); return; }

        int size = out.size();
        glass(c, n, out);
        lights(c, n, out);
        climate(c, n, most, least, out);
        sound(c, n, most, least, out);
        if (out.size() > size) return;

        // --- an app, named or after "تطبيق"
        String t = " " + String.join(" ", c.stems) + " ";
        for (Map.Entry<String, String[]> e : APPS.entrySet()) {
            if (t.contains(" " + e.getKey() + " ") && (c.on || !c.acts())) { out.add(appCmd(e.getValue())); return; }
        }
        int at = Math.max(c.stems.indexOf("تطبيق"), c.stems.indexOf("برنامج"));
        if (c.on && at >= 0 && at + 1 < c.words.size()) out.add(appCmd(String.join(" ", c.words.subList(at + 1, c.words.size()))));
    }

    private static Cmd appCmd(String... names) { return new Cmd(Kind.APP, String.join("|", names), 0, ""); }

    private static boolean navigation(Clause c, List<Cmd> out) {
        List<String> w = c.words;
        for (int i = 0; i < w.size(); i++) {
            boolean go = set("وديني ودينا خذني خذنا اخذني دليني دلني روحني وصلني وصلنا").contains(w.get(i));
            boolean route = set("ملاحه الملاحه طريق الطريق نافيكيشن").contains(w.get(i));
            if (!go && !route) continue;
            List<String> rest = new ArrayList<>(w.subList(i + 1, w.size()));
            boolean to = false;
            while (!rest.isEmpty() && set("الي علي ل لل لي").contains(rest.get(0))) { rest.remove(0); to = true; }
            if (rest.isEmpty()) { out.add(say("لوين؟ كول وديني إلى، وبعدها اسم المكان")); return true; }
            String place = String.join(" ", rest);
            if (!to && place.startsWith("لل")) place = "ال" + place.substring(2);
            else if (!to && route) continue;
            out.add(call("navigate_to", "فتحت الملاحة إلى " + place).with("destination", place));
            return true;
        }
        return false;
    }

    /** Seats and the steering wheel, whose heating is not the cabin's. */
    private static boolean seats(Clause c, List<Cmd> out) {
        if (c.has("ستيرن سكان مقود دركسون")) {
            if (!c.has("تدفيه دفي حراره سخن سخونه") && !c.acts()) return false;
            out.add(set("steeringWheel", "heating", c.off ? "off" : "on", c.off ? "طفيت تدفئة المقود" : "شغلت تدفئة المقود"));
            return true;
        }
        if (!c.has("مقعد مقاعد كشن كشنات كرسي كراسي")) return false;
        boolean massage = c.has("مساج تدليك"), cool = c.has("تهويه تبريد برد هوا هواء");
        if (!massage && !cool && !c.has("تدفيه دفي حراره سخن سخونه")) return false;
        String kind = massage ? "massage" : cool ? "ventilation" : "heating";
        String level = c.off ? "off" : c.has("قليل واطي خفيف") || c.down ? "low" : "high";
        List<String> seats = new ArrayList<>();
        boolean rear = c.has("خلفي خلفيه ورا وراني"), left = c.has("يسار ايسر يسري"), right = c.has("يمين ايمن يمني");
        if (c.has("راكب صدر جانبي")) seats.add("passenger");
        if (c.has("سايق سواق")) seats.add("driver");
        if (rear && !massage) { if (!right || left) seats.add("rearLeft"); if (!left || right) seats.add("rearRight"); }
        if (seats.isEmpty()) { seats.add("driver"); if (c.has("مقاعد كشنات كراسي")) seats.add("passenger"); }
        String what = massage ? "مساج" : cool ? "تهوية" : "تدفئة";
        for (int i = 0; i < seats.size(); i++) {
            out.add(set("seat", seats.get(i) + "." + kind, level, i > 0 ? "" : (c.off ? "طفيت " : "شغلت ") + what + (seats.size() > 1 ? " المقاعد" : " المقعد")));
        }
        return true;
    }

    /** Windows, the blind, the roof and the boot. */
    private static void glass(Clause c, int n, List<Cmd> out) {
        if (c.has("شمسيه ستاره برده بردات")) {
            int v = n >= 0 && n <= 100 ? n : c.has("نص نصف") ? 50 : c.off || c.up && !c.on ? 0 : c.on || c.down ? 100 : -1;
            if (v >= 0) out.add(set("sunshade", "percent", String.valueOf(v), v == 0 ? "سديت الستارة" : v == 100 ? "فتحت الستارة" : "الستارة على " + v + " بالمية"));
            return;
        }
        boolean roof = c.has("سقف فوكيه فوقيه فوقانيه فوكانيه بانوراما") || c.has("فتحه") && !c.has("شباك شبابيك");
        if (roof) { if (c.acts()) out.add(say("فتحة السقف ما أتحكم بيها، حتى تبقى أمان")); return; }
        if (c.has("صندوق دبه جنطه شنطه باكاج")) {
            if (c.stop && !c.on) out.add(call("trunk", "وقفت الصندوق").with("value", c.has("وقف اوقف") ? "stop" : "close"));
            else if (c.on || c.up) out.add(call("trunk", "فتحت الصندوق").with("value", "open"));
            else if (c.off || c.down) out.add(call("trunk", "سديت الصندوق").with("value", "close"));
            return;
        }
        boolean many = c.has("شبابيك نوافذ جامات جام زجاجات") && !c.stems.contains("جام");
        boolean one = c.has("شباك نافذه جامه زجاج") || c.stems.contains("جام");
        if (!many && !one || c.has("ضباب بخار ثلج")) return;
        Set<String> w = new LinkedHashSet<>();
        boolean rear = c.has("خلفي خلفيه ورا وراني وره"), left = c.has("يسار ايسر يسري"), right = c.has("يمين ايمن يمني");
        if (c.has("امامي اماميه كدام قدام كداميه")) { if (!right) w.add("driver"); if (!left) w.add("passenger"); }
        if (c.has("سايق سواق سايقه")) w.add("driver");
        if (c.has("راكب صدر جانبي")) w.add("passenger");
        if (rear) { if (!right || left) w.add("rearLeft"); if (!left || right) w.add("rearRight"); }
        if (w.isEmpty() && (many || c.has("كل كلها جميع كلهن"))) w.addAll(Arrays.asList("driver", "passenger", "rearLeft", "rearRight"));
        if (w.isEmpty() && right) w.add("passenger");
        if (w.isEmpty()) w.add("driver");
        // A window that goes up closes; one that goes down opens.
        boolean open = c.on || c.down && !c.off, shut = c.off && !c.on || c.up;
        boolean halt = c.has("وقف اوقف وقفه توقف") && !c.has("سد اغلق");
        String value, said;
        if (halt) { value = "stop"; said = "وقفت "; }
        else if (n > 0 && n < 100) { value = null; said = ""; }
        else if (c.has("نص نصف")) { value = "half"; said = "نص فتحة "; }
        else if (c.has("شويه شوي قليل") && open) { value = "breath"; said = "فتحت شوية "; }
        else if (open && !shut) { value = "open"; said = "فتحت "; }
        else if (shut) { value = "close"; said = "سديت "; }
        else return;
        String names = w.size() >= 4 ? "كل الشبابيك" : w.size() > 1 ? "الشبابيك" : w.contains("driver") ? "شباك السائق" : w.contains("passenger") ? "شباك الراكب" : "الشباك الخلفي";
        int i = 0;
        for (String x : w) {
            String s = i++ > 0 ? "" : value == null ? names + " مفتوح " + n + " بالمية" : said + names;
            out.add(value == null ? set("window", x + ".position", String.valueOf(100 - n), s) : set("window", x, value, s));
        }
    }

    private static void lights(Clause c, int n, List<Cmd> out) {
        boolean ambient = c.has("محيطه محيطيه محيطي محيط امبينت امبيانت اجواء");
        boolean light = c.has("اناره انوار ضوا ضوه ضو ضوء اضويه اضاءه اضاء لايت لايتات كلوب كلوبات نور");
        if (!light && !ambient) return;
        if (ambient || c.has("لون")) {
            for (String[] x : COLORS) if (c.has(x[0])) { out.add(set("ambient", "color", x[1], "لون الإضاءة المحيطة " + x[2])); return; }
            if (c.has("متحركه متغيره ديناميكيه ملونه")) { out.add(set("ambient", "dynamic", c.off ? "off" : "on", c.off ? "وقفت الألوان المتحركة" : "شغلت الألوان المتحركة")); return; }
            if (n >= 1 && n <= 6) { out.add(set("ambient", "brightness", String.valueOf(n), "سطوع الإضاءة المحيطة " + n)); return; }
            if (c.up || c.down) { out.add(set("ambient", "brightness", c.up ? "6" : "1", c.up ? "رفعت الإضاءة المحيطة" : "خففت الإضاءة المحيطة")); return; }
            out.add(say("كول لي اللون، مثل: الإضاءة المحيطة أحمر"));
            return;
        }
        if (c.has("خارجيه خارجي اماميه امامي بره برا هاي طويل")) { out.add(say("الأضوية الخارجية ما أتحكم بيها")); return; }
        if (c.on || c.off || c.up || c.down) {
            boolean off = c.off || c.down;
            out.add(set("cabin", "light", off ? "off" : "on", off ? "طفيت الإنارة الداخلية" : "شغلت الإنارة الداخلية"));
        }
    }

    private static void climate(Clause c, int n, boolean most, boolean least, List<Cmd> out) {
        if (c.has("ثلاجه")) {
            boolean heat = c.has("سخن تسخين حار تدفيه");
            String v = c.off ? "off" : heat ? "heat" : "cool";
            out.add(set("fridge", "mode", v, c.off ? "طفيت الثلاجة" : heat ? "الثلاجة على التسخين" : "شغلت الثلاجة"));
            return;
        }
        if (c.has("ضباب بخار ثلج دفروست ديفروست تضبيب")) {
            // "طفي الضباب" is said for "take it off the glass" as well as for "switch it off": only a plain switch-off word turns it off.
            boolean rear = c.has("خلفي خلفيه ورا وراني"), front = c.has("امامي اماميه كدام قدام"), off = c.off && !c.has("ازاله شيل امسح");
            if (!rear || front) out.add(set("ac", "frontDefrost", off ? "off" : "on", off ? "طفيت إزالة الضباب الأمامي" : "شغلت إزالة الضباب الأمامي"));
            if (rear) out.add(set("ac", "rearDefrost", off ? "off" : "on", off ? "طفيت إزالة الضباب الخلفي" : "شغلت إزالة الضباب الخلفي"));
            return;
        }
        boolean fan = c.has("مروحه مروحيه بنكه"), cold = c.has("بردان بردانه بردانين بردنا بارده سكعه"), hot = c.has("حران حرانين محترين مشوب مشوبه حاره حرينا شوب");
        boolean heat = c.has("تدفيه دفي دفيني دفو هيتر سخن سخني تسخين دفايه"), cool = c.has("تبريد بردني تبرد");
        boolean ac = c.has("مكيف تكييف سبلت كونديشن مبرده ايسي") || cool, temp = c.has("حراره درجه درجات حراره");
        boolean air = c.has("هوا هواء هوه مكيف تكييف تبريد");

        if (c.has("وجه وجهي ويه ويهي رجل رجلين رجليه رجلي قدم اقدام") && (air || fan || c.put)) {
            boolean face = c.has("وجه وجهي ويه ويهي"), feet = c.has("رجل رجلين رجليه رجلي قدم اقدام");
            out.add(set("ac", "windMode", face && feet ? "faceAndFeet" : face ? "face" : "feet", face && feet ? "الهواء على الوجه والرجلين" : face ? "الهواء على الوجه" : "الهواء على الرجلين"));
            return;
        }
        if (c.has("تدوير") || c.has("هوا هواء هوه") && c.has("داخلي خارجي")) {
            boolean in = !c.has("خارجي نقي");
            out.add(set("ac", "airSource", in ? "inside" : "outside", in ? "الهواء من داخل السيارة" : "الهواء من الخارج"));
            return;
        }
        if (fan) {
            if (n >= 0 && n <= 7) out.add(set("ac", "fan", String.valueOf(n), "المروحة على " + n));
            else if (most) out.add(set("ac", "fan", "7", "المروحة على الأعلى"));
            else if (least && !c.down) out.add(set("ac", "fan", "1", "المروحة على الأقل"));
            else if (c.up) out.add(new Cmd(Kind.FAN_STEP, "", 1, ""));
            else if (c.down) out.add(new Cmd(Kind.FAN_STEP, "", -1, ""));
            else if (c.off) out.add(set("ac", "power", "off", "طفيت المكيف"));
            else if (c.on) out.add(set("ac", "power", "on", "شغلت المكيف"));
            return;
        }
        if (cold || heat) {
            if (c.off) { out.add(set("ac", "power", "off", "طفيت التدفئة")); return; }
            int t = n >= 17 && n <= 33 ? n : most ? 32 : 28;
            out.add(set("ac", "power", "on", ""));
            out.add(set("ac", "temperature", String.valueOf(t), "شغلت التدفئة على " + t));
            return;
        }
        if (cool && most) {
            out.add(set("ac", "power", "on", ""));
            out.add(set("ac", "temperature", "17", ""));
            out.add(set("ac", "fan", "7", "أقصى تبريد"));
            return;
        }
        if (hot) {
            out.add(set("ac", "power", "on", ""));
            out.add(set("ac", "temperature", "20", "شغلت التبريد على 20"));
            return;
        }
        if (ac && c.has("تلقائي اوتوماتيك اوتو")) { out.add(set("ac", "auto", "auto", "المكيف على التلقائي")); return; }
        if (n >= 17 && n <= 33 && (temp || ac) && !c.off) {
            if (ac && c.on) out.add(set("ac", "power", "on", ""));
            out.add(set("ac", "temperature", String.valueOf(n), "الحرارة على " + n));
            return;
        }
        if ((temp || ac) && n > 0 && (n < 17 || n > 33) && !(c.up || c.down)) { out.add(say("الحرارة بين 17 و 33")); return; }
        if (temp || ac && (c.up || c.down)) {
            // "ارفع درجتين": a small number with up or down is how far, not where to. For cooling, more is colder.
            int by = n >= 1 && n <= 10 ? n : c.has("درجتين") ? 2 : c.has("شويه شوي") ? 1 : 2;
            boolean warmer = c.up;
            if (cool && !temp) warmer = !warmer;
            if (c.up || c.down) out.add(new Cmd(Kind.TEMP_STEP, "", warmer ? by : -by, ""));
            else if (c.off && ac) out.add(set("ac", "power", "off", "طفيت المكيف"));
            return;
        }
        if (ac) {
            if (c.off) out.add(set("ac", "power", "off", "طفيت المكيف"));
            else if (c.on) { out.add(set("ac", "power", "on", cool ? "" : "شغلت المكيف")); if (cool) out.add(set("ac", "compressor", "on", "شغلت التبريد")); }
        }
    }

    private static void sound(Clause c, int n, boolean most, boolean least, List<Cmd> out) {
        if (c.has("صوت فوليوم")) {
            if (c.off || c.has("اكتم كتم سكت اسكت")) out.add(set("audio", "mediaMute", "mute", "كتمت الصوت"));
            else if (c.on) out.add(set("audio", "mediaMute", "unmute", "رجعت الصوت"));
            else if (most && n < 0 && (c.up || c.put)) out.add(set("audio", "volume", "39", "الصوت على الأعلى"));
            else if (n >= 0 && n <= 39) out.add(set("audio", "volume", String.valueOf(n), "الصوت على " + n));
            else if (c.up || c.down) out.add(new Cmd(Kind.VOLUME_STEP, "", c.up ? 5 : -5, ""));
            return;
        }
        if (c.has("اكتم كتم اسكت")) { out.add(set("audio", "mediaMute", "mute", "كتمت الصوت")); return; }
        boolean music = c.has("موسيقي اغنيه اغاني غنيه مقطع اناشيد انشوده");
        if (c.has("تالي تاليه بعدها بعده التاليه") && (music || c.words.size() <= 3)) { out.add(call("media_control", "التالي").with("action", "next")); return; }
        if (c.has("سابق سابقه قبلها قبله") && (music || c.words.size() <= 3)) { out.add(call("media_control", "السابق").with("action", "previous")); return; }
        if (music && c.off) out.add(call("media_control", "وقفت الموسيقى").with("action", "pause"));
        else if (music && c.on) out.add(call("media_control", "شغلت الموسيقى").with("action", "play"));
    }
}
