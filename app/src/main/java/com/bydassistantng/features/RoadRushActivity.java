package com.bydassistantng.features;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * سباق الطريق — a simple 3-lane dodging game: tap the left or right half of the
 * screen to switch lanes and avoid oncoming cars. Score rises with distance.
 * Pure on-screen game; no car access.
 */
public class RoadRushActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(new Game(this));
    }

    private static class Obstacle { int lane; float y; }

    private class Game extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Handler h = new Handler(Looper.getMainLooper());
        private final Random rnd = new Random();
        private final List<Obstacle> obs = new ArrayList<>();
        private int lane = 1;                 // 0,1,2
        private float speed, dist, spawnT;
        private boolean over;
        private int accent;

        Game(Context c) {
            super(c);
            accent = UiTheme.theme(c).accent;
            reset();
            h.post(loop);
        }

        private void reset() {
            obs.clear(); lane = 1; speed = 8; dist = 0; spawnT = 0; over = false;
        }

        private final Runnable loop = new Runnable() {
            public void run() {
                if (!over) step();
                invalidate();
                h.postDelayed(this, 16);
            }
        };

        private void step() {
            int w = getWidth(), h2 = getHeight();
            if (w == 0) return;
            speed += 0.002f;
            dist += speed;
            spawnT += speed;
            float gap = Math.max(260, 620 - dist / 40f);
            if (spawnT >= gap) {
                spawnT = 0;
                Obstacle o = new Obstacle();
                o.lane = rnd.nextInt(3); o.y = -200;
                obs.add(o);
            }
            float carY = h2 - dp(140);
            for (Iterator<Obstacle> it = obs.iterator(); it.hasNext(); ) {
                Obstacle o = it.next();
                o.y += speed;
                if (o.lane == lane && Math.abs(o.y - carY) < dp(90)) over = true;
                if (o.y > h2 + 200) it.remove();
            }
        }

        private float laneX(int w, int l) {
            float lw = w / 3f;
            return lw * l + lw / 2f;
        }

        @Override protected void onDraw(Canvas cv) {
            int w = getWidth(), h2 = getHeight();
            cv.drawColor(Color.rgb(20, 22, 28));
            // lane dividers
            p.setColor(Color.rgb(70, 75, 85)); p.setStrokeWidth(dp(3));
            for (int i = 1; i < 3; i++) {
                float x = w / 3f * i;
                for (float y = (dist % 80); y < h2; y += 80) cv.drawLine(x, y, x, y + 40, p);
            }
            // obstacles
            for (Obstacle o : obs) {
                p.setColor(Color.rgb(220, 90, 80));
                float cx = laneX(w, o.lane);
                cv.drawRoundRect(cx - dp(32), o.y - dp(52), cx + dp(32), o.y + dp(52), 18, 18, p);
            }
            // player car
            p.setColor(accent);
            float px = laneX(w, lane), py = h2 - dp(140);
            cv.drawRoundRect(px - dp(34), py - dp(56), px + dp(34), py + dp(56), 20, 20, p);
            // score
            p.setColor(Color.WHITE); p.setTextSize(dp(22));
            p.setTextAlign(Paint.Align.RIGHT);
            cv.drawText("النقاط: " + (int) (dist / 40), w - dp(16), dp(36), p);
            p.setTextAlign(Paint.Align.LEFT);
            if (over) {
                p.setColor(0xCC000000); cv.drawRect(0, 0, w, h2, p);
                p.setColor(Color.WHITE); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(dp(34));
                cv.drawText("انتهت اللعبة", w / 2f, h2 / 2f - dp(20), p);
                p.setTextSize(dp(20));
                cv.drawText("النتيجة: " + (int) (dist / 40), w / 2f, h2 / 2f + dp(16), p);
                cv.drawText("المس للإعادة", w / 2f, h2 / 2f + dp(56), p);
                p.setTextAlign(Paint.Align.LEFT);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() != MotionEvent.ACTION_DOWN) return true;
            if (over) { reset(); return true; }
            if (e.getX() < getWidth() / 2f) { if (lane < 2) lane++; }   // RTL: left half -> move toward larger lane index
            else { if (lane > 0) lane--; }
            return true;
        }

        private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            h.removeCallbacks(loop);
        }
    }
}
