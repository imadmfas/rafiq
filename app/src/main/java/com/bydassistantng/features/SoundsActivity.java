package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * لوحة الأصوات — a soundboard of fully synthesized effects (no audio files):
 * horn, double beep, siren, alarm, reverse beep, applause, laser, ding.
 */
public class SoundsActivity extends Activity {
    private static final int SR = 44100;

    private final String[] names = {"بوق", "تنبيه مزدوج", "صفّارة إنذار", "منبّه",
            "تنبيه الرجوع", "تصفيق", "ليزر", "رنين"};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 14);
        root.setPadding(pad, pad, pad, pad);
        sv.addView(root);

        TextView title = new TextView(this);
        title.setText("لوحة الأصوات");
        title.setTextColor(Color.WHITE); title.setTextSize(24); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        GridLayout grid = new GridLayout(this);
        int cols = getResources().getConfiguration().screenWidthDp >= 600 ? 4 : 2;
        grid.setColumnCount(cols);
        grid.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(grid);
        int gw = (getResources().getDisplayMetrics().widthPixels - pad * 2 - UiTheme.dp(this, 10) * cols) / cols;

        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView tile = new TextView(this);
            tile.setText(names[i]);
            tile.setTextColor(Color.WHITE); tile.setTextSize(17); tile.setTypeface(Typeface.DEFAULT_BOLD);
            tile.setGravity(Gravity.CENTER);
            tile.setBackground(UiTheme.tileBg(this, 0xFF5A3A2E));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = gw; lp.height = UiTheme.dp(this, 88);
            lp.setMargins(UiTheme.dp(this,5),UiTheme.dp(this,5),UiTheme.dp(this,5),UiTheme.dp(this,5));
            tile.setLayoutParams(lp);
            tile.setOnClickListener(v -> play(idx));
            grid.addView(tile);
        }
        setContentView(sv);
    }

    private void play(int idx) {
        new Thread(() -> {
            short[] s;
            switch (idx) {
                case 0: s = horn(); break;
                case 1: s = concat(tone(1500, 90, 0.5, 0), silence(60), tone(1500, 90, 0.5, 0)); break;
                case 2: s = siren(); break;
                case 3: s = alarm(); break;
                case 4: s = reverseBeep(); break;
                case 5: s = applause(); break;
                case 6: s = laser(); break;
                default: s = concat(tone(1200, 120, 0.5, 0.004), tone(1800, 200, 0.4, 0.004)); break;
            }
            emit(s);
        }).start();
    }

    private short[] horn() {
        // two detuned low square-ish tones
        int n = SR * 600 / 1000; short[] o = new short[n];
        for (int i = 0; i < n; i++) {
            double t = (double) i / SR;
            double a = Math.signum(Math.sin(2*Math.PI*400*t)) * 0.3 + Math.signum(Math.sin(2*Math.PI*405*t)) * 0.3;
            double env = Math.min(1, i/2000.0) * Math.min(1, (n-i)/3000.0);
            o[i] = (short)(a*env*0.6*32767);
        }
        return o;
    }
    private short[] siren() {
        int n = SR * 2; short[] o = new short[n];
        for (int i = 0; i < n; i++) {
            double t = (double) i / SR;
            double f = 700 + 500 * Math.sin(2*Math.PI*0.8*t);
            o[i] = (short)(Math.sin(2*Math.PI*f*t)*0.5*32767);
        }
        return o;
    }
    private short[] alarm() {
        short[] o = new short[0];
        for (int k = 0; k < 4; k++) o = concat(o, tone(1000, 120, 0.5, 0), silence(80));
        return o;
    }
    private short[] reverseBeep() {
        short[] o = new short[0];
        for (int k = 0; k < 5; k++) o = concat(o, tone(1800, 150, 0.4, 0.003), silence(150));
        return o;
    }
    private short[] applause() {
        int n = SR * 1500 / 1000; short[] o = new short[n];
        java.util.Random r = new java.util.Random();
        double claps = 0;
        for (int i = 0; i < n; i++) {
            claps *= 0.9;
            if (r.nextDouble() < 0.02) claps = 1;
            double env = Math.min(1, i/8000.0) * Math.min(1, (n-i)/20000.0);
            o[i] = (short)((r.nextDouble()*2-1) * claps * env * 0.5 * 32767);
        }
        return o;
    }
    private short[] laser() {
        int n = SR * 400 / 1000; short[] o = new short[n];
        for (int i = 0; i < n; i++) {
            double t = (double) i / SR;
            double f = 2000 * Math.exp(-6*t) + 200;
            double env = Math.exp(-5*t);
            o[i] = (short)(Math.sin(2*Math.PI*f*t)*env*0.5*32767);
        }
        return o;
    }

    private short[] tone(double freq, int ms, double amp, double decay) {
        int n = SR * ms / 1000; short[] o = new short[n];
        for (int i = 0; i < n; i++) {
            double env = decay > 0 ? Math.exp(-i * decay) : Math.min(1, i/300.0) * Math.min(1, (n-i)/300.0);
            o[i] = (short)(Math.sin(2*Math.PI*freq*i/SR)*env*amp*32767);
        }
        return o;
    }
    private short[] silence(int ms) { return new short[SR * ms / 1000]; }
    private short[] concat(short[]... parts) {
        int t = 0; for (short[] p : parts) t += p.length;
        short[] o = new short[t]; int off = 0;
        for (short[] p : parts) { System.arraycopy(p, 0, o, off, p.length); off += p.length; }
        return o;
    }

    private void emit(short[] all) {
        try {
            int bytes = Math.max(all.length * 2, 1024);
            AudioTrack tr;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                tr = new AudioTrack.Builder()
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(SR)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setBufferSizeInBytes(bytes).setTransferMode(AudioTrack.MODE_STATIC).build();
            } else {
                tr = new AudioTrack(AudioManager.STREAM_MUSIC, SR, AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT, bytes, AudioTrack.MODE_STATIC);
            }
            tr.write(all, 0, all.length);
            tr.setNotificationMarkerPosition(all.length);
            tr.setPlaybackPositionUpdateListener(new AudioTrack.OnPlaybackPositionUpdateListener() {
                public void onMarkerReached(AudioTrack t) { try { t.release(); } catch (Exception ignored) { } }
                public void onPeriodicNotification(AudioTrack t) { }
            });
            tr.play();
        } catch (Exception ignored) { }
    }
}
