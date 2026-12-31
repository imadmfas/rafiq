package com.bydassistantng.shell;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.Random;

/**
 * Living home-screen themes drawn in code. Each has a shape of its own that moves with the car: the shape grows with the speed,
 * its rings and hubs are real readings. A reading the car did not give is a short dim line, never a made-up number.
 * Everything a frame needs is kept between frames, so that drawing makes no garbage.
 */
class AiThemes {
    static final String[] NAMES = {"نواة", "عصبي", "شفق", "مدار", "موجة", "نجمة بابل",
            "جناح", "أوتوبان", "نصل", "حلبة", "ملكي", "تيتان"};
    static final int COUNT = 12;
    /** From here on: the luxury designs, drawn by [LuxThemes]. */
    static final int LUX = 6;

    /** Background, bar, card, raised card, muted text, first, second and third colour of each theme. */
    private static final int[][] COLORS = {
            {0xFF0B0710, 0xFF140C1A, 0xFF1E1327, 0xFF2A1B36, 0xFFB7A3B9, 0xFFFF5D73, 0xFFFFB057, 0xFF8A6BFF},
            {0xFF03151A, 0xFF062127, 0xFF0B2D35, 0xFF123D46, 0xFF8FB5B5, 0xFF3CF2C8, 0xFF25A7BD, 0xFFF4FF8A},
            {0xFF040B1C, 0xFF07132B, 0xFF0E1E3D, 0xFF172B52, 0xFF9DB0CF, 0xFF45F0A2, 0xFF3F83FF, 0xFFE25CFF},
            {0xFF0B0C0F, 0xFF131519, 0xFF1C1F25, 0xFF282C34, 0xFFA3ABB5, 0xFFFF6F1F, 0xFFBFE9FF, 0xFFFFC36B},
            {0xFF0A062B, 0xFF120B3E, 0xFF1C1353, 0xFF291D6E, 0xFFAAA3D6, 0xFFFF3D9A, 0xFF29C5FF, 0xFFFFE066},
            {0xFF051640, 0xFF081E54, 0xFF0E2969, 0xFF173782, 0xFFA7B8DD, 0xFFF2C14E, 0xFF27C9BF, 0xFFFFF0C9},
            {0xFF0E0A0D, 0xFF171114, 0xFF231A1F, 0xFF32252C, 0xFFBBA8A6, 0xFFE9A57C, 0xFF8C78FF, 0xFFFFDCC4},
            {0xFF05080D, 0xFF0A1018, 0xFF121B27, 0xFF1B2838, 0xFF9FB0C4, 0xFF4FB3FF, 0xFFFF4B3A, 0xFFE9F2FF},
            {0xFF090B07, 0xFF11140C, 0xFF1A1F13, 0xFF272E1C, 0xFFABB59B, 0xFFC6FF1A, 0xFF6F8A2A, 0xFFF4FFD6},
            {0xFF0D0606, 0xFF180A0A, 0xFF251010, 0xFF361818, 0xFFC4AAA5, 0xFFFF3B30, 0xFFF4EAD5, 0xFFFFB020},
            {0xFF04150F, 0xFF082019, 0xFF0D2C22, 0xFF143B2E, 0xFFA9BFB1, 0xFFEBDDB8, 0xFFB9C7C1, 0xFF56B08A},
            {0xFF090C11, 0xFF11151C, 0xFF191F28, 0xFF252D39, 0xFFA3AFBF, 0xFF3D86FF, 0xFFD8DFE8, 0xFF7FE3FF},
    };

    static int color(int theme, int slot) { return COLORS[theme][slot]; }

    /** What is shown. Negative or NaN means the car gave no reading. */
    static final class State {
        double speed = -1, soc = -1, range = -1, fuel = -1, power = Double.NaN;
        String gear = "";
        /** 0 to 1 while the theme unfolds after it is opened. */
        float intro = 1f;
        /** Grows with time, faster the harder the car works: what moves with the car uses this, so that it never jumps. */
        double travel;
    }

    private static final int POINTS = 84, STRANDS = 26, NODES = 54, BARS = 96;

    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path = new Path();
    final RectF r = new RectF();
    final Typeface light = Typeface.create("sans-serif-light", Typeface.NORMAL);
    final Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private final float[] nx = new float[NODES], ny = new float[NODES], np = new float[NODES];
    private final int[] ea = new int[NODES * 3], eb = new int[NODES * 3];
    private int edges;

    int theme = -1;
    float w, h, d, cx, cy;
    int c1, c2, c3, muted;
    private Shader glow, sweepLine;
    private final Shader[] curtains = new Shader[3];

    /** @param t seconds the animation has run (slower while driving, still in the light mode) */
    void draw(Canvas cv, int theme, float w, float h, float d, State s, double t) {
        if (w < 1 || h < 1) return;
        if (theme != this.theme || w != this.w || h != this.h) prepare(theme, w, h, d);
        float in = ease(s.intro);
        switch (theme) {
            case 0: core(cv, s, t, in); break;
            case 1: neural(cv, s, t, in); break;
            case 2: aurora(cv, s, t, in); break;
            case 3: orbit(cv, s, t, in); break;
            case 4: pulse(cv, s, t, in); break;
            case 5: star(cv, s, t, in); break;
            default: more(cv, theme, s, t, in);
        }
        p.setShader(null);
        p.setAlpha(255);
    }

    /** The designs of the subclass. */
    void more(Canvas cv, int theme, State s, double t, float in) { }

    private void prepare(int theme, float w, float h, float d) {
        this.theme = theme; this.w = w; this.h = h; this.d = d;
        cx = w / 2f; cy = h * 0.49f;
        int[] c = COLORS[theme];
        muted = c[4]; c1 = c[5]; c2 = c[6]; c3 = c[7];
        glow = new RadialGradient(cx, cy, Math.max(1, h * 0.62f), new int[]{a(c1, 70), a(c3, 26), a(c3, 0)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        sweepLine = new LinearGradient(cx - h * 0.4f, cy - h * 0.4f, cx + h * 0.4f, cy + h * 0.4f, new int[]{c2, c1, c3},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        int[] cc = {c1, c2, c3};
        for (int i = 0; i < 3; i++) {
            curtains[i] = new LinearGradient(0, h * (0.02f + 0.07f * i), 0, h * (0.62f + 0.05f * i),
                    new int[]{a(cc[i], 0), a(cc[i], i == 2 ? 78 : 120), a(cc[i], 0)}, new float[]{0f, 0.34f, 1f}, Shader.TileMode.CLAMP);
        }
        if (theme == 1) network();
    }

    // ---------------------------------------------------------------- نواة: a core of light strands

    private void core(Canvas cv, State s, double t, float in) {
        float energy = energy(s);
        float rad = h * 0.36f * (0.7f + 0.3f * in);
        halo(cv, 1f);
        p.setStyle(Paint.Style.STROKE);
        p.setShader(sweepLine);
        for (int k = 0; k < STRANDS; k++) {
            float f = k / (float) (STRANDS - 1);
            path.reset();
            for (int i = 0; i <= POINTS; i++) {
                double an = Math.PI * 2 * i / POINTS;
                double wave = Math.sin(an * 3 + t * 0.9 + f * 2.6) * 0.075
                        + Math.sin(an * 2 - t * 0.6 + f * 4.4) * 0.07
                        + Math.sin(an * 5 + t * 1.3 - f * 3.0) * 0.022 * (1 + energy * 2);
                float rr = (float) (rad * (0.88 + 0.12 * f + wave * (0.45 + 1.1 * energy) * (0.35 + f)));
                float x = cx + rr * (float) Math.cos(an), y = cy + rr * (float) Math.sin(an);
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            p.setStrokeWidth((k % 9 == 0 ? 2.2f : 1f) * d);
            p.setAlpha(Math.round((k % 9 == 0 ? 235 : 60 + 90 * f) * in));
            cv.drawPath(path, p);
        }
        p.setShader(null);
        speed(cv, s, cx, cy + h * 0.06f, h * 0.27f);
        float o = (1 - in) * w * 0.06f;
        readout(cv, w * 0.05f - o, h * 0.34f, false, "البطارية", s.soc, "%", s.soc / 100, c1);
        readout(cv, w * 0.05f - o, h * 0.78f, false, "المدى", s.range, "كم", -1, c1);
        readout(cv, w * 0.95f + o, h * 0.34f, true, "الوقود", s.fuel, "%", s.fuel / 100, c2);
        readoutPower(cv, w * 0.95f + o, h * 0.78f, true, s, c2);
    }

    // ---------------------------------------------------------------- عصبي: signals running through a network

    private void network() {
        Random rnd = new Random(1501);
        float gap = h * 0.40f;
        for (int i = 0; i < NODES; i++) {
            int tries = 0;
            do {
                nx[i] = w * (0.02f + 0.96f * rnd.nextFloat());
                ny[i] = h * (0.03f + 0.94f * rnd.nextFloat());
            } while (tries++ < 60 && (Math.hypot((nx[i] - cx), (ny[i] - cy)) < gap || near(i, h * 0.105f)));
            np[i] = rnd.nextFloat();
        }
        edges = 0;
        for (int i = 0; i < NODES; i++) {
            int b1 = -1, b2 = -1;
            double d1 = 1e9, d2 = 1e9;
            for (int j = 0; j < NODES; j++) {
                if (j == i) continue;
                double q = Math.hypot(nx[i] - nx[j], ny[i] - ny[j]);
                if (q < d1) { d2 = d1; b2 = b1; d1 = q; b1 = j; } else if (q < d2) { d2 = q; b2 = j; }
            }
            ea[edges] = i; eb[edges++] = b1;
            ea[edges] = i; eb[edges++] = b2;
            if (Math.abs(nx[i] - cx) < h * 0.72f) { ea[edges] = i; eb[edges++] = -1; } // into the middle
        }
    }

    private boolean near(int i, float min) {
        for (int j = 0; j < i; j++) if (Math.hypot(nx[i] - nx[j], ny[i] - ny[j]) < min) return true;
        return false;
    }

    private void neural(Canvas cv, State s, double t, float in) {
        float energy = energy(s), ring = h * 0.33f;
        halo(cv, 0.8f);
        for (int e = 0; e < edges; e++) {
            float x0 = nx[ea[e]], y0 = ny[ea[e]], x1, y1;
            if (eb[e] < 0) {
                double an = Math.atan2(y0 - cy, x0 - cx);
                x1 = cx + ring * (float) Math.cos(an); y1 = cy + ring * (float) Math.sin(an);
            } else { x1 = nx[eb[e]]; y1 = ny[eb[e]]; }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(d);
            p.setColor(a(c2, Math.round((eb[e] < 0 ? 95 : 70) * in)));
            cv.drawLine(x0, y0, x1, y1, p);
            // a signal on its way
            float f = (float) ((t * (0.16 + 0.10 * np[ea[e]]) + s.travel * 0.2 + np[ea[e]] * 3 + e * 0.37) % 1.0);
            if ((e * 7) % 3 == 0) {
                p.setStyle(Paint.Style.FILL);
                float px = x0 + (x1 - x0) * f, py = y0 + (y1 - y0) * f;
                p.setColor(a(c3, Math.round(70 * in)));
                cv.drawCircle(px, py, 5 * d, p);
                p.setColor(a(c3, Math.round(255 * in)));
                cv.drawCircle(px, py, 2 * d, p);
            }
        }
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < NODES; i++) {
            float beat = 0.5f + 0.5f * (float) Math.sin(t * 1.4 + np[i] * 20);
            p.setColor(a(c1, Math.round((110 + 130 * beat) * in)));
            cv.drawCircle(nx[i], ny[i], (1.8f + 1.8f * np[i] + beat) * d, p);
        }
        gauge(cv, cx, cy, ring, 7 * d, 135, 270, fraction(s.speed, 200) * in, c1, a(c2, 60));
        speed(cv, s, cx, cy + h * 0.06f, h * 0.25f);
        hub(cv, w * 0.13f, h * 0.27f, "البطارية", s.soc, "%", s.soc / 100, in);
        hub(cv, w * 0.13f, h * 0.76f, "المدى", s.range, "كم", -1, in);
        hub(cv, w * 0.87f, h * 0.27f, "الوقود", s.fuel, "%", s.fuel / 100, in);
        hub(cv, w * 0.87f, h * 0.76f, "القدرة", Double.isNaN(s.power) ? -1e9 : s.power, "kW", -1, in);
    }

    private void hub(Canvas cv, float x, float y, String label, double v, String unit, double frac, float in) {
        float rr = h * 0.155f * (0.6f + 0.4f * in);
        p.setStyle(Paint.Style.FILL);
        p.setColor(COLORS[theme][1]);
        cv.drawCircle(x, y, rr, p);
        gauge(cv, x, y, rr, 3 * d, -90, 360, frac < 0 ? 0 : (float) frac * in, c1, a(c2, 110));
        boolean none = missing(v);
        text(cv, label, x, y - rr * 0.36f, h * 0.045f, muted, Paint.Align.CENTER, medium);
        if (none) dash(cv, x, y + rr * 0.14f, h * 0.05f);
        else text(cv, String.valueOf(Math.round(v)), x, y + rr * 0.30f, h * 0.105f, 0xFFFFFFFF, Paint.Align.CENTER, medium);
        text(cv, unit, x, y + rr * 0.68f, h * 0.04f, muted, Paint.Align.CENTER, medium);
    }

    // ---------------------------------------------------------------- شفق: curtains of light

    private void aurora(Canvas cv, State s, double t, float in) {
        float energy = energy(s);
        p.setStyle(Paint.Style.FILL);
        for (int b = 0; b < 3; b++) {
            for (int fold = 0; fold < 3; fold++) {
                path.reset();
                float base = h * (0.10f + 0.09f * b + 0.03f * fold);
                path.moveTo(0, h);
                for (int i = 0; i <= 48; i++) {
                    float x = w * i / 48f;
                    double u = i / 48.0 * Math.PI * 2;
                    float y = base + (float) (Math.sin(u * (0.9 + 0.35 * b) + t * (0.32 + 0.07 * b) + b * 2.1 + fold * 0.55) * h * 0.105
                            + Math.sin(u * 2.3 - t * 0.41 + b + fold * 0.8) * h * 0.05 * (1 + energy));
                    path.lineTo(x, y + (1 - in) * h * 0.5f);
                }
                path.lineTo(w, h);
                path.close();
                p.setShader(curtains[b]);
                p.setAlpha(Math.round(150 * in));
                cv.drawPath(path, p);
            }
        }
        p.setShader(null);
        speed(cv, s, cx, h * 0.52f, h * 0.40f);
        // the ridge under the lights carries the readings
        float y = h * 0.86f;
        float[] xs = {0.14f, 0.38f, 0.62f, 0.86f};
        String[] labels = {"البطارية", "المدى", "الوقود", "القدرة"};
        String[] units = {"%", "كم", "%", "kW"};
        double[] vs = {s.soc, s.range, s.fuel, Double.isNaN(s.power) ? -1e9 : s.power};
        double[] fr = {s.soc / 100, -1, s.fuel / 100, -1};
        for (int i = 0; i < 4; i++) {
            float x = w * xs[i];
            text(cv, labels[i], x, y - h * 0.105f, h * 0.05f, muted, Paint.Align.CENTER, medium);
            if (missing(vs[i])) dash(cv, x, y - h * 0.02f, h * 0.06f);
            else value(cv, x, y + h * 0.01f, h * 0.105f, String.valueOf(Math.round(vs[i])), units[i], Paint.Align.CENTER);
            if (fr[i] < 0) continue;   // no share of a whole to show
            float half = w * 0.085f, yy = y + h * 0.075f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(4 * d);
            p.setColor(0x26FFFFFF);
            cv.drawLine(x - half, yy, x + half, yy, p);
            if (fr[i] > 0) {
                p.setColor(i == 0 ? c1 : c3);
                cv.drawLine(x + half, yy, x + half - 2 * half * (float) Math.min(1, fr[i]) * in, yy, p);
            }
            p.setStrokeCap(Paint.Cap.BUTT);
        }
    }

    // ---------------------------------------------------------------- مدار: readings as orbits

    private void orbit(Canvas cv, State s, double t, float in) {
        float energy = energy(s);
        float[] rr = {h * 0.445f, h * 0.375f, h * 0.315f};
        // far orbits, only there to give depth
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(d);
        for (int i = 0; i < 5; i++) {
            float q = h * (0.60f + 0.17f * i);
            p.setColor(a(c2, Math.round((44 - 7 * i) * in)));
            cv.drawCircle(cx, cy, q, p);
            double an = t * (0.22 - 0.03 * i) * (i % 2 == 0 ? 1 : -1) + i * 1.9;
            p.setStyle(Paint.Style.FILL);
            p.setColor(a(i % 2 == 0 ? c1 : c2, Math.round(230 * in)));
            cv.drawCircle(cx + q * (float) Math.cos(an), cy + q * (float) Math.sin(an), (i == 0 ? 4.5f : 3f) * d, p);
            p.setStyle(Paint.Style.STROKE);
        }
        // the bezel: 100 marks lit up to the speed
        float lit = fraction(s.speed, 200) * in;
        for (int i = 0; i <= 100; i++) {
            double an = Math.toRadians(135 + 270.0 * i / 100);
            boolean big = i % 10 == 0;
            float a0 = rr[0], a1 = rr[0] - (big ? h * 0.045f : h * 0.026f);
            p.setStrokeWidth((big ? 2.6f : 1.5f) * d);
            p.setColor(i <= lit * 100 && s.speed >= 0 ? c1 : a(c2, big ? 130 : 60));
            cv.drawLine(cx + a0 * (float) Math.cos(an), cy + a0 * (float) Math.sin(an),
                    cx + a1 * (float) Math.cos(an), cy + a1 * (float) Math.sin(an), p);
        }
        gauge(cv, cx, cy, rr[1], 5 * d, 135, 270, s.soc < 0 ? 0 : (float) s.soc / 100 * in, c2, a(c2, 34));
        gauge(cv, cx, cy, rr[2], 5 * d, 135, 270, s.fuel < 0 ? 0 : (float) s.fuel / 100 * in, c3, a(c3, 34));
        // a comet that runs faster with the car
        double head = t * 0.7 + s.travel * 2.2;
        for (int i = 0; i < 16; i++) {
            double an = head - i * 0.05;
            p.setStyle(Paint.Style.FILL);
            p.setColor(a(c1, Math.round((200 - 12 * i) * in)));
            cv.drawCircle(cx + h * 0.485f * (float) Math.cos(an), cy + h * 0.485f * (float) Math.sin(an), (3.2f - 0.17f * i) * d, p);
        }
        speed(cv, s, cx, cy + h * 0.06f, h * 0.24f);
        float o = (1 - in) * w * 0.05f;
        readout(cv, w * 0.045f - o, h * 0.34f, false, "البطارية", s.soc, "%", -1, c2);
        readout(cv, w * 0.045f - o, h * 0.80f, false, "الوقود", s.fuel, "%", -1, c3);
        readout(cv, w * 0.955f + o, h * 0.34f, true, "المدى", s.range, "كم", -1, c2);
        readoutPower(cv, w * 0.955f + o, h * 0.80f, true, s, c1);
    }

    // ---------------------------------------------------------------- موجة: a voice across the dark

    private void pulse(Canvas cv, State s, double t, float in) {
        float energy = energy(s), mid = h * 0.50f, step = w / BARS;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(step * 0.46f);
        for (int i = 0; i < BARS; i++) {
            float x = (i + 0.5f) * step, u = (x - cx) / (w / 2);
            float open = Math.min(1f, Math.max(0f, (Math.abs(x - cx) - h * 0.36f) / (h * 0.22f)));   // leaves room for the number
            double v = Math.abs(Math.sin(i * 0.31 + t * 1.7) * 0.55 + Math.sin(i * 0.117 - t * 1.1) * 0.45 + Math.sin(i * 0.83 + t * 2.6) * 0.18);
            float len = (float) (h * (0.02 + v * (0.15 + 0.20 * energy) * (1 - 0.55 * u * u))) * open * in;
            int col = mix(c1, c2, i / (float) (BARS - 1));
            p.setColor(a(col, Math.round(235 * open)));
            cv.drawLine(x, mid - len, x, mid + len * 0.62f, p);
            p.setColor(a(col, Math.round(46 * open)));
            cv.drawLine(x, mid + len * 0.62f + h * 0.03f, x, mid + len * 1.25f + h * 0.03f, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        speed(cv, s, cx, mid + h * 0.09f, h * 0.36f);
        readout(cv, w * 0.05f, h * 0.21f, false, "البطارية", s.soc, "%", -1, c1);
        readout(cv, w * 0.95f, h * 0.21f, true, "المدى", s.range, "كم", -1, c2);
        readout(cv, w * 0.05f, h * 0.95f, false, "الوقود", s.fuel, "%", -1, c1);
        readoutPower(cv, w * 0.95f, h * 0.95f, true, s, c2);
    }

    // ---------------------------------------------------------------- نجمة بابل: the eight-pointed star

    private void star(Canvas cv, State s, double t, float in) {
        float energy = energy(s);
        halo(cv, 0.9f);
        p.setStyle(Paint.Style.STROKE);
        // stars within stars, each turning against the next
        for (int k = 4; k >= 0; k--) {
            float rad = h * (0.40f + 0.15f * k) * (0.75f + 0.25f * in);
            double turn = (k % 2 == 0 ? 1 : -1) * (t * 0.05 + s.travel * 0.10 + (1 - in) * 1.2) + k * Math.PI / 16;
            p.setStrokeWidth((k == 0 ? 2.6f : 1.3f) * d);
            p.setColor(a(k % 2 == 0 ? c1 : c2, Math.round((k == 0 ? 255 : 96 - 19 * k) * in)));
            octagram(cv, rad, turn, 3);
            if (k < 3) {
                p.setColor(a(k % 2 == 0 ? c2 : c1, Math.round((k == 0 ? 130 : 70 - 11 * k) * in)));
                octagram(cv, rad * 0.93f, turn, 2);
            }
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(a(COLORS[theme][0], 215));
        cv.drawCircle(cx, cy, h * 0.262f, p);
        // sixty beads: lit with the battery
        float lit = s.soc < 0 ? 0 : (float) s.soc / 100 * in;
        for (int i = 0; i < 60; i++) {
            double an = Math.toRadians(-90 + 6 * i);
            boolean on = i < Math.round(lit * 60);
            p.setColor(on ? c1 : a(c1, 60));
            cv.drawCircle(cx + h * 0.262f * (float) Math.cos(an), cy + h * 0.262f * (float) Math.sin(an), (on ? 2.6f : 1.5f) * d, p);
        }
        speed(cv, s, cx, cy + h * 0.055f, h * 0.21f);
        float o = (1 - in) * w * 0.05f;
        readout(cv, w * 0.045f - o, h * 0.30f, false, "البطارية", s.soc, "%", -1, c1);
        readout(cv, w * 0.045f - o, h * 0.82f, false, "المدى", s.range, "كم", -1, c1);
        readout(cv, w * 0.955f + o, h * 0.30f, true, "الوقود", s.fuel, "%", -1, c2);
        readoutPower(cv, w * 0.955f + o, h * 0.82f, true, s, c2);
    }

    private void octagram(Canvas cv, float rad, double turn, int skip) {
        path.reset();
        if (skip == 2) {
            for (int q = 0; q < 2; q++) {
                for (int i = 0; i < 4; i++) corner(rad, turn + q * Math.PI / 4 + i * Math.PI / 2, i == 0);
                path.close();
            }
        } else {
            for (int i = 0; i < 8; i++) corner(rad, turn + i * skip * Math.PI / 4, i == 0);
            path.close();
        }
        cv.drawPath(path, p);
    }

    private void corner(float rad, double an, boolean first) {
        float x = cx + rad * (float) Math.cos(an), y = cy + rad * (float) Math.sin(an);
        if (first) path.moveTo(x, y); else path.lineTo(x, y);
    }

    // ---------------------------------------------------------------- shared parts

    void halo(Canvas cv, float strength) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(glow);
        p.setAlpha(Math.round(255 * strength));
        cv.drawCircle(cx, cy, h * 0.62f, p);
        p.setShader(null);
        p.setAlpha(255);
    }

    void gauge(Canvas cv, float x, float y, float rad, float width, float start, float sweep, float frac, int on, int off) {
        r.set(x - rad, y - rad, x + rad, y + rad);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(width);
        p.setColor(off);
        cv.drawArc(r, start, sweep, false, p);
        if (frac > 0.002f) {
            p.setColor(on);
            cv.drawArc(r, start, sweep * Math.min(1f, frac), false, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    /** The speed with its unit, and the gear letters under it. */
    void speed(Canvas cv, State s, float x, float base, float size) {
        if (s.speed < 0) dash(cv, x, base - size * 0.34f, size * 0.42f);
        else text(cv, String.valueOf(Math.round(s.speed)), x, base, size, 0xFFFFFFFF, Paint.Align.CENTER, light);
        float small = h * 0.052f;
        text(cv, "كم/س", x, base + small * 1.35f, small, muted, Paint.Align.CENTER, medium);
        String[] gears = {"P", "R", "N", "D"};
        for (int i = 0; i < 4; i++) {
            boolean on = gears[i].equals(s.gear);
            text(cv, gears[i], x + (i - 1.5f) * small * 1.35f, base + small * 2.75f, small, on ? c1 : a(muted, 120), Paint.Align.CENTER, medium);
        }
    }

    void readoutPower(Canvas cv, float x, float y, boolean right, State s, int col) {
        readout(cv, x, y, right, "القدرة", Double.isNaN(s.power) ? -1e9 : s.power, "kW", -1, col);
    }

    void readout(Canvas cv, float x, float base, boolean right, String label, double v, String unit, double frac, int col) {
        Paint.Align al = right ? Paint.Align.RIGHT : Paint.Align.LEFT;
        text(cv, label, x, base - h * 0.125f, h * 0.05f, muted, al, medium);
        if (missing(v)) dash(cv, right ? x - h * 0.03f : x + h * 0.03f, base - h * 0.04f, h * 0.06f);
        else value(cv, x, base, h * 0.13f, String.valueOf(Math.round(v)), unit, al);
        if (frac < 0) return;
        float len = w * 0.13f, y = base + h * 0.055f, x0 = right ? x - len : x;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(4 * d);
        p.setColor(0x24FFFFFF);
        cv.drawLine(x0, y, x0 + len, y, p);
        p.setColor(col);
        float f = (float) Math.max(0.01, Math.min(1, frac)) * len;
        cv.drawLine(right ? x - f : x, y, right ? x : x + f, y, p);
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    /** A number with its unit beside it, placed as one. */
    void value(Canvas cv, float x, float base, float size, String v, String unit, Paint.Align al) {
        p.setTypeface(medium);
        p.setTextSize(size);
        float vw = p.measureText(v);
        p.setTextSize(size * 0.42f);
        float uw = p.measureText(unit), gap = size * 0.14f, all = vw + gap + uw;
        float left = al == Paint.Align.LEFT ? x : al == Paint.Align.RIGHT ? x - all : x - all / 2;
        text(cv, v, left, base, size, 0xFFFFFFFF, Paint.Align.LEFT, medium);
        text(cv, unit, left + vw + gap, base, size * 0.42f, muted, Paint.Align.LEFT, medium);
    }

    void text(Canvas cv, String s, float x, float y, float size, int col, Paint.Align al, Typeface f) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(f);
        p.setTextAlign(al);
        p.setTextSize(size);
        p.setColor(col);
        cv.drawText(s, x, y, p);
    }

    /** No reading: a short dim line. */
    void dash(Canvas cv, float x, float y, float width) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(2.5f * d);
        p.setColor(a(muted, 130));
        cv.drawLine(x - width / 2, y, x + width / 2, y, p);
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    static boolean missing(double v) { return Double.isNaN(v) || v < -1e6 || v == -1; }

    static float fraction(double v, double max) { return v < 0 ? 0 : (float) Math.min(1, v / max); }

    static float energy(State s) {
        float a = fraction(s.speed, 140);
        float b = Double.isNaN(s.power) ? 0 : (float) Math.min(1, Math.abs(s.power) / 120);
        return Math.max(a, b);
    }

    static float ease(float x) { float q = 1 - Math.max(0, Math.min(1, x)); return 1 - q * q * q; }

    static int a(int color, int alpha) { return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24); }

    static int mix(int a, int b, float f) {
        int rr = Math.round(((a >> 16) & 255) * (1 - f) + ((b >> 16) & 255) * f);
        int gg = Math.round(((a >> 8) & 255) * (1 - f) + ((b >> 8) & 255) * f);
        int bb = Math.round((a & 255) * (1 - f) + (b & 255) * f);
        return 0xFF000000 | rr << 16 | gg << 8 | bb;
    }
}
