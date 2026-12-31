package com.imadbyd.phone;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** The battery as the gauge of the app's own icon, with the range under it. */
final class Ring extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float shown;
    private Integer level;
    private String under = "";
    private boolean live;
    private ValueAnimator anim;

    Ring(Context c) { super(c); setLayerType(LAYER_TYPE_SOFTWARE, null); }

    void set(Integer level, String under, boolean live) {
        this.under = under;
        this.live = live;
        float to = level == null ? 0 : level;
        if (this.level == null ? level != null : !this.level.equals(level)) {
            this.level = level;
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(shown, to).setDuration(900);
            anim.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidate(); });
            anim.start();
        }
        setContentDescription(level == null ? "البطارية غير معروفة" : "البطارية " + level + " بالمئة. " + under);
        invalidate();
    }

    @Override protected void onDraw(Canvas g) {
        float w = getWidth(), h = getHeight(), r = Math.min(w, h * 1.12f) / 2 * .84f, x = w / 2, y = h * .54f;
        RectF o = new RectF(x - r, y - r, x + r, y + r);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(r * .11f);
        p.setColor(0x1AFFFFFF);
        g.drawArc(o, 135, 270, false, p);
        if (level != null) {
            int a = live ? 255 : 110;
            boolean low = level <= 15;
            p.setShader(new LinearGradient(x - r, y + r, x + r, y - r, low ? new int[]{0xFFFF5A5F, 0xFFFFA24C} : new int[]{0xFF4C8DFF, 0xFFE9C46A, 0xFFFFE9B0}, null, Shader.TileMode.CLAMP));
            p.setAlpha(a);
            float sweep = 270 * shown / 100;
            g.drawArc(o, 135, Math.max(1, sweep), false, p);
            p.setShader(null);
            double t = Math.toRadians(135 + sweep);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFF8E6);
            p.setAlpha(a);
            g.drawCircle(x + r * (float) Math.cos(t), y + r * (float) Math.sin(t), r * .065f, p);
        }
        p.setStrokeWidth(r * .02f);
        p.setStyle(Paint.Style.STROKE);
        for (int k = 0; k <= 18; k++) {
            double t = Math.toRadians(135 + k * 15);
            float in = r * (k % 3 == 0 ? .76f : .80f), out = r * .85f;
            p.setColor(k % 3 == 0 ? 0x80FFFFFF : 0x38FFFFFF);
            g.drawLine(x + in * (float) Math.cos(t), y + in * (float) Math.sin(t), x + out * (float) Math.cos(t), y + out * (float) Math.sin(t), p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(live ? 0xFFFFFFFF : 0xB0FFFFFF);
        p.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        p.setTextSize(r * .62f);
        g.drawText(level == null ? "—" : Math.round(shown) + "%", x, y + r * .16f, p);
        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(r * .15f);
        p.setColor(0xFF9FB2D3);
        g.drawText("البطارية", x, y - r * .40f, p);
        p.setTextSize(r * .17f);
        p.setColor(live ? 0xFFE9C46A : 0xFF9FB2D3);
        g.drawText(under, x, y + r * .50f, p);
    }
}
