package com.bydassistantng.shell;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

/**
 * Designs in the spirit of luxury and sports cars: a lounge, a motorway, a blade, a race track, a watchmaker's dials and a titanium
 * hypercar. They are this app's own drawings; they carry no maker's name, badge or screen.
 */
final class LuxThemes extends AiThemes {
    private final Typeface serif = Typeface.create("serif", Typeface.NORMAL);
    private final Typeface condensed = Typeface.create("sans-serif-condensed", Typeface.BOLD);

    @Override void more(Canvas cv, int theme, State s, double t, float in) {
        switch (theme - LUX) {
            case 0: suite(cv, s, t, in); break;
            case 1: motorway(cv, s, t, in); break;
            case 2: blade(cv, s, t, in); break;
            case 3: track(cv, s, t, in); break;
            case 4: royal(cv, s, t, in); break;
            default: titan(cv, s, t, in);
        }
    }

    private static float cos(double a) { return (float) Math.cos(a); }
    private static float sin(double a) { return (float) Math.sin(a); }

    private void stroke(float width, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setColor(color);
    }

    private void fill(int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
    }

    /** A mark of a dial, from one radius to another. */
    private void mark(Canvas cv, float x, float y, double an, float from, float to) {
        float c = cos(an), q = sin(an);
        cv.drawLine(x + from * c, y + from * q, x + to * c, y + to * q, p);
    }

    private static String whole(double v) { return String.valueOf(Math.round(v)); }

    // ---------------------------------------------------------------- جناح: two glass dials over a ribbon of cabin light

    private void suite(Canvas cv, State s, double t, float in) {
        // folds of light, copper on one side and violet on the other
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int k = 0; k < 22; k++) {
            float f = k / 21f;
            path.reset();
            for (int i = 0; i <= 40; i++) {
                float u = i / 40f;
                double y = h * (0.80 + 0.17 * f) - Math.sin(u * Math.PI) * h * (0.30 - 0.16 * f)
                        + Math.sin(u * 5.2 + t * 0.35 + f * 2.2) * h * 0.045 * (1 - 0.4 * f);
                if (i == 0) path.moveTo(0, (float) y); else path.lineTo(w * u, (float) y);
            }
            stroke((k == 0 ? 2.4f : 1f) * d, a(mix(c1, c2, f), Math.round((k == 0 ? 230 : 95 - 66 * f) * in)));
            cv.drawPath(path, p);
        }
        float rad = h * 0.36f * (0.85f + 0.15f * in), y = h * 0.46f, xl = w * 0.25f, xr = w * 0.75f;
        for (int side = 0; side < 2; side++) {
            float x = side == 0 ? xl : xr;
            fill(a(COLORS(0), 235));
            cv.drawCircle(x, y, rad, p);
            stroke(1.2f * d, a(c3, 60));
            cv.drawCircle(x, y, rad, p);
            stroke(1.2f * d, a(c3, 70));
            for (int i = 0; i <= 54; i++) mark(cv, x, y, Math.toRadians(135 + 5 * i), rad * 0.93f, rad * (i % 9 == 0 ? 0.83f : 0.89f));
        }
        float lit = fraction(s.speed, 220) * in;
        arc(cv, xl, y, rad * 0.97f, 135, 270 * lit, c1);
        float charge = s.soc < 0 ? 0 : (float) s.soc / 100 * in;
        arc(cv, xr, y, rad * 0.97f, 135, 270 * charge, c2);
        big(cv, s.speed, xl, y + rad * 0.20f, rad * 0.66f, light);
        text(cv, "كم/س", xl, y + rad * 0.48f, h * 0.05f, muted, Paint.Align.CENTER, medium);
        big(cv, s.soc, xr, y + rad * 0.20f, rad * 0.66f, light);
        text(cv, "البطارية %", xr, y + rad * 0.48f, h * 0.05f, muted, Paint.Align.CENTER, medium);
        text(cv, s.gear.isEmpty() ? "" : s.gear, cx, h * 0.36f, h * 0.22f, c3, Paint.Align.CENTER, light);
        small(cv, cx, h * 0.52f, "المدى", s.range, "كم");
        small(cv, cx - w * 0.10f, h * 0.93f, "الوقود", s.fuel, "%");
        small(cv, cx + w * 0.10f, h * 0.93f, "القدرة", kw(s), "kW");
    }

    /** An arc that ends in a point of light. */
    private void arc(Canvas cv, float x, float y, float rad, float start, float sweep, int color) {
        if (sweep < 0.5f) sweep = 0.5f;
        r.set(x - rad, y - rad, x + rad, y + rad);
        p.setStrokeCap(Paint.Cap.ROUND);
        stroke(9 * d, a(color, 50));
        cv.drawArc(r, start, sweep, false, p);
        stroke(3.4f * d, color);
        cv.drawArc(r, start, sweep, false, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        double an = Math.toRadians(start + sweep);
        fill(a(color, 80));
        cv.drawCircle(x + rad * cos(an), y + rad * sin(an), 8 * d, p);
        fill(0xFFFFFFFF);
        cv.drawCircle(x + rad * cos(an), y + rad * sin(an), 3 * d, p);
    }

    // ---------------------------------------------------------------- أوتوبان: a road between two slanted scales

    private void motorway(Canvas cv, State s, double t, float in) {
        float vy = h * 0.60f, spread = w * 0.30f;
        for (int k = -4; k <= 4; k++) {
            stroke((Math.abs(k) == 2 ? 2f : 1f) * d, a(c1, Math.round((Math.abs(k) == 2 ? 150 : 45) * in)));
            cv.drawLine(cx + k * w * 0.012f, vy, cx + k * spread * 0.42f, h, p);
        }
        // the lane's dashes come towards the car as it moves
        double phase = (t * 0.10 + s.travel * 1.6) % 1.0;
        for (int i = 0; i < 6; i++) {
            float a0 = (float) Math.pow((i + phase) / 6.0, 2.2), a1 = (float) Math.pow((i + phase + 0.45) / 6.0, 2.2);
            stroke((1.5f + 6 * a0) * d, a(c3, Math.round((60 + 180 * Math.min(1, a0 * 2)) * in)));
            cv.drawLine(cx, vy + (h - vy) * a0, cx, vy + (h - vy) * Math.min(1, a1), p);
        }
        slant(cv, -1, fraction(s.speed, 240) * in, 240);
        float pw = Double.isNaN(s.power) ? 0 : (float) Math.min(1, Math.abs(s.power) / 200);
        slant(cv, 1, pw * in, 200);
        big(cv, s.speed, cx, h * 0.40f, h * 0.36f, medium);
        text(cv, "كم/س", cx, h * 0.49f, h * 0.05f, muted, Paint.Align.CENTER, medium);
        gears(cv, s, cx, h * 0.57f, h * 0.055f);
        float o = (1 - in) * w * 0.05f;
        readout(cv, w * 0.04f - o, h * 0.36f, false, "البطارية", s.soc, "%", s.soc / 100, c1);
        readout(cv, w * 0.04f - o, h * 0.80f, false, "المدى", s.range, "كم", -1, c1);
        readout(cv, w * 0.96f + o, h * 0.36f, true, "الوقود", s.fuel, "%", s.fuel / 100, c1);
        readoutPower(cv, w * 0.96f + o, h * 0.80f, true, s, c1);
    }

    /** One side's scale: leaning bars that climb along a bent line, the last fifth in the warning colour. */
    private void slant(Canvas cv, int side, float frac, int max) {
        int n = 45;
        for (int i = 0; i < n; i++) {
            float f = i / (float) (n - 1), y = h * (0.95f - 0.88f * f);
            float bend = Math.abs(f - 0.5f) * 2;
            float x = cx + side * (w * 0.275f - w * 0.075f * bend);
            float len = (i % 11 == 0 ? 0.040f : 0.026f) * w;
            boolean on = frac > 0 && f <= frac;
            int col = f > 0.8f ? c2 : c1;
            stroke(h * 0.0115f, on ? col : a(f > 0.8f ? c2 : c3, 46));
            cv.drawLine(x, y, x + side * len, y - h * 0.012f, p);
            if (i % 11 == 0 && i < n - 1) text(cv, String.valueOf(Math.round(max * f)), x - side * w * 0.022f, y + h * 0.012f, h * 0.036f, muted, Paint.Align.CENTER, medium);
        }
    }

    // ---------------------------------------------------------------- نصل: sharp facets and a comb of cells

    private void blade(Canvas cv, State s, double t, float in) {
        // facets that open from the middle
        for (int side = -1; side <= 1; side += 2) {
            for (int k = 0; k < 5; k++) {
                float x0 = cx + side * (w * (0.17f + 0.055f * k)), lean = side * w * 0.085f;
                path.reset();
                path.moveTo(x0 + lean, 0);
                path.lineTo(x0 + lean + side * w * 0.036f, 0);
                path.lineTo(x0 + side * w * 0.020f, h * 0.60f);
                path.lineTo(x0, h * 0.60f);
                path.close();
                float beat = 0.5f + 0.5f * sin(t * 1.1 - k * 0.9);
                fill(a(k == 0 ? c1 : c2, Math.round((k == 0 ? 210 : (62 - 12 * k) * (0.5f + 0.5f * beat)) * in)));
                cv.drawPath(path, p);
            }
        }
        // the comb: 3 rows, lit from the left with the speed
        float rr = h * 0.062f, dx = rr * 1.74f;
        int cols = (int) (w / dx) + 1;
        float lit = fraction(s.speed, 260) * in;
        for (int row = 0; row < 3; row++) {
            float y = h * 0.735f + row * rr * 1.52f;
            for (int i = 0; i < cols; i++) {
                float x = (i + (row % 2 == 0 ? 0.25f : 0.75f)) * dx;
                float f = x / w;
                boolean on = f <= lit && lit > 0;
                float wave = 0.5f + 0.5f * sin(t * 1.6 - i * 0.42 + row * 0.8);
                hexagon(x, y, rr * 0.86f);
                if (on) { fill(mix(c2, c1, Math.min(1f, f / Math.max(0.01f, lit)))); cv.drawPath(path, p); }
                else { stroke(1.1f * d, a(c1, Math.round((26 + 50 * wave) * in))); cv.drawPath(path, p); }
            }
        }
        p.setTextSkewX(-0.22f);
        big(cv, s.speed, cx, h * 0.42f, h * 0.44f, condensed);
        p.setTextSkewX(0f);
        text(cv, "كم/س", cx, h * 0.51f, h * 0.05f, muted, Paint.Align.CENTER, medium);
        gears(cv, s, cx, h * 0.605f, h * 0.06f);
        float o = (1 - in) * w * 0.05f;
        readout(cv, w * 0.03f - o, h * 0.24f, false, "البطارية", s.soc, "%", -1, c1);
        readout(cv, w * 0.03f - o, h * 0.54f, false, "المدى", s.range, "كم", -1, c1);
        readout(cv, w * 0.97f + o, h * 0.24f, true, "الوقود", s.fuel, "%", -1, c1);
        readoutPower(cv, w * 0.97f + o, h * 0.54f, true, s, c1);
    }

    private void hexagon(float x, float y, float rad) {
        path.reset();
        for (int i = 0; i < 6; i++) {
            double an = Math.PI / 6 + i * Math.PI / 3;
            if (i == 0) path.moveTo(x + rad * cos(an), y + rad * sin(an)); else path.lineTo(x + rad * cos(an), y + rad * sin(an));
        }
        path.close();
    }

    // ---------------------------------------------------------------- حلبة: one great dial and the lights of the grid

    private void track(Canvas cv, State s, double t, float in) {
        float rad = h * 0.47f, y0 = h * 0.52f;
        // the lights run inwards with the power; at rest they breathe
        float pw = Double.isNaN(s.power) ? 0 : (float) Math.min(1, Math.max(0, s.power) / 150);
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 8; i++) {
                float x = cx + side * (w * 0.455f - i * w * 0.030f);
                boolean on = pw * 8 > i + 0.2f;
                int col = i < 4 ? c3 : c1;
                fill(on ? col : a(col, Math.round(38 + 26 * (0.5f + 0.5f * sin(t * 1.5 - i * 0.6)))));
                cv.drawCircle(x, h * 0.085f, h * 0.022f, p);
            }
        }
        fill(0xFF050303);
        cv.drawCircle(cx, y0, rad, p);
        stroke(2.5f * d, a(c2, 210));
        cv.drawCircle(cx, y0, rad, p);
        stroke(6 * d, a(c1, 70));
        cv.drawCircle(cx, y0, rad * 0.965f, p);
        int max = 280;
        for (int i = 0; i <= 56; i++) {
            double an = Math.toRadians(135 + 270.0 * i / 56);
            boolean big = i % 8 == 0, mid = i % 4 == 0;
            stroke((big ? 3f : 1.3f) * d, i >= 44 ? c1 : a(c2, big ? 255 : 150));
            mark(cv, cx, y0, an, rad * 0.92f, rad * (big ? 0.80f : mid ? 0.84f : 0.88f));
            if (big) text(cv, String.valueOf(max * i / 56), cx + rad * 0.67f * cos(an), y0 + rad * 0.67f * sin(an) + h * 0.02f, h * 0.058f, i >= 44 ? c1 : c2, Paint.Align.CENTER, condensed);
        }
        // the needle sweeps over the whole dial once when the theme opens
        float swing = in < 1 ? sin(in * Math.PI) : 0;
        double an = Math.toRadians(135 + 270 * Math.max(swing, fraction(s.speed, max)));
        stroke(9 * d, a(c1, 50));
        mark(cv, cx, y0, an, rad * 0.14f, rad * 0.86f);
        stroke(3.2f * d, c1);
        mark(cv, cx, y0, an, -rad * 0.16f, rad * 0.88f);
        fill(0xFF1A0E0E);
        cv.drawCircle(cx, y0, rad * 0.13f, p);
        stroke(2 * d, a(c2, 170));
        cv.drawCircle(cx, y0, rad * 0.13f, p);
        text(cv, s.gear, cx, y0 + rad * 0.055f, rad * 0.16f, c2, Paint.Align.CENTER, condensed);
        big(cv, s.speed, cx, y0 + rad * 0.62f, rad * 0.32f, condensed);
        text(cv, "كم/س", cx, y0 + rad * 0.79f, h * 0.045f, muted, Paint.Align.CENTER, medium);
        float o = (1 - in) * w * 0.05f;
        readout(cv, w * 0.045f - o, h * 0.43f, false, "البطارية", s.soc, "%", s.soc / 100, c1);
        readout(cv, w * 0.045f - o, h * 0.82f, false, "المدى", s.range, "كم", -1, c1);
        readout(cv, w * 0.955f + o, h * 0.43f, true, "الوقود", s.fuel, "%", s.fuel / 100, c3);
        readoutPower(cv, w * 0.955f + o, h * 0.82f, true, s, c3);
    }

    // ---------------------------------------------------------------- ملكي: a watchmaker's dials on engraved metal

    private void royal(Canvas cv, State s, double t, float in) {
        // engraving: circles whose centres turn slowly on a circle
        float turn = (float) (t * 0.03 + s.travel * 0.03);
        stroke(0.8f * d, a(c1, Math.round(34 * in)));
        for (int i = 0; i < 40; i++) {
            double an = turn + i * Math.PI * 2 / 40;
            cv.drawCircle(cx + h * 0.42f * cos(an), h * 0.5f + h * 0.42f * sin(an), h * 0.42f, p);
        }
        float rad = h * 0.445f, y0 = h * 0.5f;
        watch(cv, cx, y0, rad, fraction(s.speed, 240) * in, 6, 240, 0.115f);
        big(cv, s.speed, cx, y0 + rad * 0.56f, rad * 0.30f, serif);
        text(cv, "كم/س", cx, y0 + rad * 0.73f, h * 0.042f, muted, Paint.Align.CENTER, medium);
        text(cv, s.gear, cx, y0 - rad * 0.28f, rad * 0.22f, c3, Paint.Align.CENTER, serif);
        float sr = h * 0.27f, xl = w * 0.15f, xr = w * 0.85f, ys = h * 0.40f;
        watch(cv, xl, ys, sr, s.soc < 0 ? 0 : (float) s.soc / 100 * in, 4, 100, 0.15f);
        watch(cv, xr, ys, sr, s.fuel < 0 ? 0 : (float) s.fuel / 100 * in, 4, 100, 0.15f);
        text(cv, "البطارية", xl, ys + sr * 0.76f, h * 0.045f, muted, Paint.Align.CENTER, medium);
        text(cv, "الوقود", xr, ys + sr * 0.76f, h * 0.045f, muted, Paint.Align.CENTER, medium);
        small(cv, xl, h * 0.90f, "المدى", s.range, "كم");
        small(cv, xr, h * 0.90f, "القدرة", kw(s), "kW");
    }

    /** A dial with fine marks, numerals and a slender hand. */
    private void watch(Canvas cv, float x, float y, float rad, float frac, int parts, int max, float size) {
        fill(a(COLORS(1), 245));
        cv.drawCircle(x, y, rad, p);
        stroke(2.2f * d, a(c2, 220));
        cv.drawCircle(x, y, rad, p);
        stroke(0.9f * d, a(c1, 150));
        cv.drawCircle(x, y, rad * 0.955f, p);
        int n = parts * 10;
        for (int i = 0; i <= n; i++) {
            double an = Math.toRadians(135 + 270.0 * i / n);
            boolean big = i % 10 == 0;
            stroke((big ? 2f : 0.9f) * d, a(c1, big ? 255 : 130));
            mark(cv, x, y, an, rad * 0.92f, rad * (big ? 0.83f : 0.88f));
            if (big) text(cv, String.valueOf(max * i / n), x + rad * 0.68f * cos(an), y + rad * 0.68f * sin(an) + rad * size * 0.35f, rad * size, c1, Paint.Align.CENTER, serif);
        }
        double an = Math.toRadians(135 + 270 * frac);
        float c = cos(an), q = sin(an), wide = rad * 0.028f;
        path.reset();
        path.moveTo(x + rad * 0.84f * c, y + rad * 0.84f * q);
        path.lineTo(x - wide * q, y + wide * c);
        path.lineTo(x - rad * 0.16f * c, y - rad * 0.16f * q);
        path.lineTo(x + wide * q, y - wide * c);
        path.close();
        fill(c1);
        cv.drawPath(path, p);
        fill(c3);
        cv.drawCircle(x, y, rad * 0.045f, p);
    }

    // ---------------------------------------------------------------- تيتان: a ruler of speed on woven carbon

    private void titan(Canvas cv, State s, double t, float in) {
        float step = h * 0.05f;
        for (int i = 0; i < (int) ((w + h) / step); i++) {
            stroke(step * 0.30f, a(c2, 9));
            cv.drawLine(i * step - h, h, i * step, 0, p);
        }
        // a gleam that passes over the weave
        float gx = (float) ((t * 0.09) % 1.0) * (w + h * 2) - h;
        for (int i = 0; i < 9; i++) {
            stroke(h * 0.05f, a(c2, 5));
            cv.drawLine(gx + i * h * 0.035f - h * 0.5f, h, gx + i * h * 0.035f + h * 0.5f, 0, p);
        }
        // the ruler slides under a fixed mark
        double v = Math.max(0, s.speed) * in;
        float mid = h * 0.70f, perUnit = w / 130f;
        int first = Math.max(0, (int) ((v - 66) / 2) * 2);
        for (int k = first; k <= v + 66; k += 2) {
            float x = cx + (float) (k - v) * perUnit, edge = 1 - Math.min(1f, Math.abs(x - cx) / (w * 0.5f));
            boolean big = k % 20 == 0, half = k % 10 == 0;
            stroke((big ? 3f : 1.4f) * d, a(k <= v ? c1 : c2, Math.round(255 * Math.min(1f, edge * 1.8f))));
            cv.drawLine(x, mid, x, mid - h * (big ? 0.085f : half ? 0.058f : 0.034f), p);
            if (big) text(cv, String.valueOf(k), x, mid + h * 0.075f, h * 0.056f, a(0xFFFFFFFF, Math.round(210 * Math.min(1f, edge * 1.8f))), Paint.Align.CENTER, medium);
        }
        stroke(1.5f * d, a(c2, 90));
        cv.drawLine(w * 0.03f, mid, w * 0.97f, mid, p);
        path.reset();
        path.moveTo(cx - h * 0.026f, mid - h * 0.135f);
        path.lineTo(cx + h * 0.026f, mid - h * 0.135f);
        path.lineTo(cx, mid - h * 0.090f);
        path.close();
        fill(c3);
        cv.drawPath(path, p);
        big(cv, s.speed, cx, h * 0.41f, h * 0.42f, light);
        text(cv, "كم/س", cx, h * 0.50f, h * 0.05f, muted, Paint.Align.CENTER, medium);
        gears(cv, s, cx, h * 0.93f, h * 0.06f);
        float o = (1 - in) * w * 0.05f;
        readout(cv, w * 0.04f - o, h * 0.24f, false, "البطارية", s.soc, "%", s.soc / 100, c1);
        readout(cv, w * 0.96f + o, h * 0.24f, true, "الوقود", s.fuel, "%", s.fuel / 100, c3);
        small(cv, w * 0.12f, h * 0.95f, "المدى", s.range, "كم");
        small(cv, w * 0.88f, h * 0.95f, "القدرة", kw(s), "kW");
    }

    // ---------------------------------------------------------------- shared

    private int COLORS(int slot) { return color(theme, slot); }

    private static double kw(State s) { return Double.isNaN(s.power) ? -1e9 : s.power; }

    private void big(Canvas cv, double v, float x, float base, float size, Typeface f) {
        if (v < 0) dash(cv, x, base - size * 0.34f, size * 0.42f);
        else text(cv, whole(v), x, base, size, 0xFFFFFFFF, Paint.Align.CENTER, f);
    }

    private void small(Canvas cv, float x, float base, String label, double v, String unit) {
        text(cv, label, x, base - h * 0.09f, h * 0.045f, muted, Paint.Align.CENTER, medium);
        if (missing(v)) dash(cv, x, base - h * 0.025f, h * 0.06f);
        else value(cv, x, base, h * 0.085f, whole(v), unit, Paint.Align.CENTER);
    }

    private static final String[] GEARS = {"P", "R", "N", "D"};

    private void gears(Canvas cv, State s, float x, float base, float size) {
        for (int i = 0; i < 4; i++) {
            text(cv, GEARS[i], x + (i - 1.5f) * size * 1.35f, base, size, GEARS[i].equals(s.gear) ? c1 : a(muted, 120), Paint.Align.CENTER, medium);
        }
    }
}
