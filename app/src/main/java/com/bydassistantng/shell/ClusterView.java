package com.bydassistantng.shell;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

import java.util.Locale;

/**
 * The home screen's instrument cluster, drawn in code in one of several styles:
 * a central speed tunnel with the gear letters, flanked by panels for 0–100,
 * power, battery and range. A dash stands for a value the car did not give.
 */
public class ClusterView extends View {

    public static final String[] STYLE_NAMES = {"النفق", "Vector", "Turbo", "Hyper Sport", "دائري كلاسيكي", "عربي", "فاخر ذهبي", "Minimal",
            "نواة", "عصبي", "شفق", "مدار", "موجة", "نجمة بابل",
            "جناح", "أوتوبان", "نصل", "حلبة", "ملكي", "تيتان"};
    /** The designs offered, in order. The rest were the tunnel again in other colours: it now takes any colour (see styleOf). */
    public static final int[] GALLERY = {14, 15, 16, 17, 18, 19, 8, 9, 10, 11, 12, 13, 0, 4};
    /** Group of each style for the gallery filter: 0 classic, 3 luxury, 4 living themes. */
    public static final int[] STYLE_GROUP = {0, 2, 2, 2, 0, 1, 3, 0, 4, 4, 4, 4, 4, 4, 3, 3, 3, 3, 3, 3};
    /** From this style on, the style is a living theme (see AiThemes) that also gives the whole shell its colours. */
    public static final int LIVING = 8;

    private int style;
    private double speed = -1, soc = -1, range = -1, power = Double.NaN, peak = Double.NaN, zeroTo100 = -1;
    private String gear = "";
    private boolean arabicDigits;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();

    public ClusterView(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    /** The design in use. One of the former copies of the tunnel becomes the tunnel, in the colour that copy had. */
    public static int styleOf(Context c) {
        android.content.SharedPreferences p = Ui.prefs(c);
        int s = p.getInt("cluster_style", 0);
        if (s <= 0 || s == 4 || s >= LIVING) return Math.min(s, STYLE_NAMES.length - 1);
        int[] was = {0, 0xFF22D3EE, 0xFFFACC15, 0xFFFF7A1A, 0, 0xFF34D399, 0xFFE7C66B, 0xFFE5E7EB};
        p.edit().putInt("cluster_style", 0).putInt("tunnel_color", was[s]).putBoolean("tunnel_arabic", s == 5).apply();
        return 0;
    }

    public static int tunnelColor(Context c) { return Ui.prefs(c).getInt("tunnel_color", 0xFFFF2E88); }

    private int tint = 0xFFFF2E88;

    /** The colour of the tunnel and the round dial. */
    public void setTint(int color) { tint = color; invalidate(); }

    public void setStyle(int s) {
        tint = tunnelColor(getContext());
        style = Math.max(0, Math.min(STYLE_NAMES.length - 1, s));
        arabicDigits = style == 0 && Ui.prefs(getContext()).getBoolean("tunnel_arabic", false);
        if (live) { ai.intro = 0f; introFrom = SystemClock.uptimeMillis(); }
        invalidate();
    }

    // ---- living themes ----
    private final AiThemes themes = new LuxThemes();
    private final AiThemes.State ai = new AiThemes.State();
    private boolean live, still;
    private long lastFrame, introFrom;
    private double seconds = 7;
    private float fuelNow = -1;

    /** The home screen's own view moves; a preview stays a still picture. [still] is the light mode. */
    public void setLive(boolean on, boolean still) {
        live = on;
        this.still = still;
        lastFrame = 0;
        if (on && !still) { ai.intro = 0f; introFrom = SystemClock.uptimeMillis(); } else ai.intro = 1f;
        invalidate();
    }

    public void setFuel(Double percent) { fuelNow = percent == null ? -1 : percent.floatValue(); }

    private void drawLiving(Canvas cv, int w, int h) {
        long now = SystemClock.uptimeMillis();
        boolean moving = live && !still;
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        // Calm while driving: the picture still answers to the car, but it does not call for attention.
        boolean driving = speed > 5;
        if (moving) {
            seconds += dt * (driving ? 0.35 : 1.0);
            ai.travel += dt * AiThemes.energy(ai) * (driving ? 0.5 : 1.0);
            ai.intro = driving ? 1f : Math.min(1f, (now - introFrom) / 1100f);
        } else ai.intro = 1f;
        float k = moving ? 1 - (float) Math.exp(-dt * 7) : 1f;
        ai.speed = follow(ai.speed, speed, k);
        ai.soc = follow(ai.soc, soc, k);
        ai.range = follow(ai.range, range, k);
        ai.fuel = follow(ai.fuel, fuelNow, k);
        ai.power = Double.isNaN(power) || Double.isNaN(ai.power) ? power : ai.power + (power - ai.power) * k;
        ai.gear = gear;
        themes.draw(cv, style - LIVING, w, h, getResources().getDisplayMetrics().density, ai, seconds);
        // One frame waits at a time: new readings redraw too, and each would otherwise start a chain of its own.
        removeCallbacks(nextFrame);
        if (moving && isShown()) postDelayed(nextFrame, driving ? 50 : 33);
    }

    private final Runnable nextFrame = this::invalidate;

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(nextFrame);
        super.onDetachedFromWindow();
    }

    private static double follow(double shown, double real, float k) {
        return real < 0 || shown < 0 || Math.abs(real - shown) < 0.05 ? real : shown + (real - shown) * k;
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        lastFrame = 0;
        if (visibility == VISIBLE) invalidate();
    }

    public void setData(Double speed, String gear, Double soc, Double range, Double power, Double peak, Double zeroTo100) {
        this.speed = speed == null ? -1 : speed;
        this.gear = gear == null ? "" : gear;
        this.soc = soc == null ? -1 : soc;
        this.range = range == null ? -1 : range;
        this.power = power == null ? Double.NaN : power;
        this.peak = peak == null ? Double.NaN : peak;
        this.zeroTo100 = zeroTo100 == null ? -1 : zeroTo100;
        invalidate();
    }

    private int[] colors() {
        int r = (tint >> 16) & 255, g = (tint >> 8) & 255, b = tint & 255;
        return new int[]{tint, tint, 0xFF000000 | (10 + r / 12) << 16 | (10 + g / 12) << 8 | (14 + b / 12)};
    }

    private String num(String s) {
        if (!arabicDigits) return s;
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) b.append(ch >= '0' && ch <= '9' ? (char) ('٠' + (ch - '0')) : ch);
        return b.toString();
    }

    @Override
    protected void onDraw(Canvas cv) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (style >= LIVING) { drawLiving(cv, w, h); return; }
        int[] col = colors();
        float d = getResources().getDisplayMetrics().density;

        if (style == 4) { drawRound(cv, w, h, col, d); return; }

        // ---- central tunnel ----
        float topW = w * 0.34f, botW = w * 0.20f;
        float cx = w / 2f, top = h * 0.04f, bot = h * 0.96f;
        path.reset();
        path.moveTo(cx - topW / 2, top);
        path.lineTo(cx + topW / 2, top);
        path.lineTo(cx + botW / 2, bot);
        path.lineTo(cx - botW / 2, bot);
        path.close();
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, top, 0, bot, (col[0] & 0x00FFFFFF) | 0x55000000, col[2], Shader.TileMode.CLAMP));
        cv.drawPath(path, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3 * d);
        p.setColor(col[0]);
        cv.drawLine(cx - topW / 2, top, cx - botW / 2, bot, p);
        cv.drawLine(cx + topW / 2, top, cx + botW / 2, bot, p);

        // speed bar ticks at the tunnel's sides, lit up to the current speed
        int ticks = 18;
        double frac = speed < 0 ? 0 : Math.min(1, speed / 200.0);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < ticks; i++) {
            float t0 = top + (bot - top) * (1 - (i + 1f) / ticks);
            float t1 = t0 + (bot - top) / ticks * 0.6f;
            boolean lit = i < Math.round(frac * ticks);
            p.setColor(lit ? col[0] : 0x33FFFFFF);
            float xl = cx - topW / 2 + (topW - botW) / 2 * (t0 - top) / (bot - top);
            cv.drawRect(xl - 12 * d, t0, xl - 4 * d, t1, p);
            float xr = cx + topW / 2 - (topW - botW) / 2 * (t0 - top) / (bot - top);
            cv.drawRect(xr + 4 * d, t0, xr + 12 * d, t1, p);
        }

        // labels
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setColor(col[0]);
        p.setTextSize(11 * d);
        p.setLetterSpacing(0.3f);
        cv.drawText(arabicDigits ? "قيادة" : "DRIVE", cx, top + h * 0.12f, p);
        p.setLetterSpacing(0f);
        p.setColor(0xFFFFFFFF);
        p.setTextSize(h * 0.26f);
        String sp = speed < 0 ? "—" : String.valueOf(Math.round(speed));
        cv.drawText(num(sp), cx, top + h * 0.50f, p);
        p.setTextSize(10 * d);
        p.setColor(0xFFB8C2D3);
        cv.drawText(arabicDigits ? "كم/س" : "KM/H", cx, top + h * 0.62f, p);

        // gear letters
        String[] gears = {"P", "R", "N", "D"};
        float gy = top + h * 0.78f;
        float gx0 = cx - 36 * d;
        p.setTextSize(13 * d);
        for (int i = 0; i < 4; i++) {
            boolean on = gears[i].equals(gear);
            p.setColor(on ? col[0] : 0x88FFFFFF);
            p.setFakeBoldText(on);
            cv.drawText(gears[i], gx0 + i * 24 * d, gy, p);
        }
        p.setFakeBoldText(false);

        // ---- side panels ----
        float pw = w * 0.28f, ph = h * 0.40f, gap = h * 0.06f;
        panel(cv, d, col, w * 0.03f, top, pw, ph, arabicDigits ? "٠-١٠٠ كم/س" : "0-100 KM/H",
                zeroTo100 < 0 ? "—" : String.format(Locale.US, "%.1f", zeroTo100), "s",
                arabicDigits ? "انطلاق من الوقوف" : "STANDING START", -1);
        panel(cv, d, col, w * 0.03f, top + ph + gap, pw, ph, arabicDigits ? "القدرة" : "POWER",
                Double.isNaN(power) ? "—" : ((power > 0 ? "+" : "") + Math.round(power)), "kW",
                Double.isNaN(peak) ? "" : ((arabicDigits ? "الذروة " : "PEAK ") + Math.round(peak) + " kW"), -1);
        panel(cv, d, col, w * 0.69f, top, pw, ph, arabicDigits ? "البطارية" : "BATTERY",
                soc < 0 ? "—" : String.valueOf(Math.round(soc)), "%", null, soc < 0 ? 0 : soc / 100.0);
        panel(cv, d, col, w * 0.69f, top + ph + gap, pw, ph, arabicDigits ? "المدى" : "RANGE",
                range < 0 ? "—" : String.valueOf(Math.round(range)), "km", null, -1);
    }

    private void panel(Canvas cv, float d, int[] col, float x, float y, float pw, float ph, String label, String value,
                       String unit, String foot, double bar) {
        r.set(x, y, x + pw, y + ph);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x14FFFFFF);
        float rad = 12 * d;
        cv.drawRoundRect(r, rad, rad, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1 * d);
        p.setColor((col[0] & 0x00FFFFFF) | 0x55000000);
        cv.drawRoundRect(r, rad, rad, p);
        p.setStyle(Paint.Style.FILL);

        p.setTextAlign(Paint.Align.LEFT);
        p.setColor(0xFFB8C2D3);
        p.setTextSize(9 * d);
        p.setLetterSpacing(0.15f);
        cv.drawText(label, x + 10 * d, y + 16 * d, p);
        p.setLetterSpacing(0f);
        p.setColor(0xFFFFFFFF);
        p.setTextSize(ph * 0.38f);
        p.setFakeBoldText(true);
        String v = num(value);
        cv.drawText(v, x + 12 * d, y + ph * 0.66f, p);
        float vw = p.measureText(v);
        p.setFakeBoldText(false);
        p.setTextSize(10 * d);
        p.setColor(0xFFB8C2D3);
        cv.drawText(unit, x + 16 * d + vw, y + ph * 0.66f, p);
        if (foot != null && !foot.isEmpty()) {
            p.setTextSize(8.5f * d);
            cv.drawText(num(foot), x + 12 * d, y + ph - 8 * d, p);
        }
        if (bar >= 0) {
            int segs = 10;
            float bw = (pw - 24 * d) / segs;
            for (int i = 0; i < segs; i++) {
                p.setColor(i < Math.round(bar * segs) ? col[0] : 0x33FFFFFF);
                cv.drawRect(x + 12 * d + i * bw, y + ph - 12 * d, x + 12 * d + i * bw + bw * 0.7f, y + ph - 8 * d, p);
            }
        }
    }

    private void drawRound(Canvas cv, int w, int h, int[] col, float d) {
        float cx = w / 2f, cy = h * 0.55f, rad = Math.min(w * 0.22f, h * 0.45f);
        r.set(cx - rad, cy - rad, cx + rad, cy + rad);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(10 * d);
        p.setColor(0x22FFFFFF);
        cv.drawArc(r, 135, 270, false, p);
        double frac = speed < 0 ? 0 : Math.min(1, speed / 200.0);
        p.setColor(col[0]);
        cv.drawArc(r, 135, (float) (270 * frac), false, p);
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(0xFFFFFFFF);
        p.setTextSize(rad * 0.6f);
        p.setFakeBoldText(true);
        cv.drawText(speed < 0 ? "—" : String.valueOf(Math.round(speed)), cx, cy + rad * 0.15f, p);
        p.setFakeBoldText(false);
        p.setTextSize(11 * d);
        p.setColor(0xFFB8C2D3);
        cv.drawText("km/h  " + gear, cx, cy + rad * 0.45f, p);
        // battery and range under the left and right side
        p.setTextSize(14 * d);
        p.setColor(0xFFFFFFFF);
        cv.drawText((soc < 0 ? "—" : Math.round(soc) + "%") + "  🔋", w * 0.15f, cy, p);
        cv.drawText((range < 0 ? "—" : Math.round(range) + " km") + "  ⟶", w * 0.85f, cy, p);
        cv.drawText(Double.isNaN(power) ? "— kW" : Math.round(power) + " kW", w * 0.15f, cy + 30 * d, p);
        cv.drawText(zeroTo100 < 0 ? "0-100 —" : String.format(Locale.US, "0-100 %.1fs", zeroTo100), w * 0.85f, cy + 30 * d, p);
    }
}
