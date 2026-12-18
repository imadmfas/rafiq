package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * أصوات المحرك — a fully procedural engine-sound generator (no audio files).
 * Synthesizes the waveform in real time with AudioTrack; an RPM slider changes
 * pitch and intensity. Profiles: EV whine, sporty combustion, deep V8, turbine.
 * Entertainment only; does not touch the car.
 */
public class EngineSoundActivity extends Activity {

    private static final int SR = 44100;
    private volatile boolean running;
    private volatile double rpm = 0.15;   // 0..1 throttle
    private volatile int profile;         // 0 EV, 1 sport, 2 V8, 3 turbine
    private Thread synth;
    private AudioTrack track;
    private Button playBtn;
    private TextView rpmLabel;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 18, 28));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("أصوات المحرك");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("صوت مُولَّد للتسلية فقط، لا يتصل بمحرك السيارة.");
        hint.setTextColor(Color.rgb(170, 190, 210));
        hint.setTextSize(13);
        root.addView(hint);

        RadioGroup profiles = new RadioGroup(this);
        profiles.setOrientation(RadioGroup.VERTICAL);
        String[] names = {"صوت كهربائي (EV)", "محرك رياضي", "محرك ثماني V8", "توربيني"};
        for (int i = 0; i < names.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setText(names[i]); rb.setId(i + 100); rb.setTextColor(Color.WHITE); rb.setTextSize(17);
            profiles.addView(rb);
        }
        ((RadioButton) profiles.getChildAt(0)).setChecked(true);
        root.addView(profiles);

        rpmLabel = new TextView(this);
        rpmLabel.setTextColor(Color.rgb(120, 220, 170));
        rpmLabel.setTextSize(18);
        rpmLabel.setGravity(Gravity.CENTER);
        rpmLabel.setPadding(0, dp(12), 0, dp(4));
        root.addView(rpmLabel);

        SeekBar gas = new SeekBar(this);
        gas.setMax(1000);
        gas.setProgress(150);
        root.addView(gas);

        playBtn = new Button(this);
        playBtn.setText("تشغيل");
        playBtn.setTextSize(22);
        playBtn.setBackgroundColor(Color.rgb(30, 90, 70));
        playBtn.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, -2);
        pp.setMargins(0, dp(16), 0, 0);
        root.addView(playBtn, pp);

        setContentView(root);
        updateLabel();

        profiles.setOnCheckedChangeListener((g, id) -> profile = id - 100);
        gas.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) { rpm = p / 1000.0; updateLabel(); }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        playBtn.setOnClickListener(v -> { if (running) stop(); else start(); });
    }

    private void updateLabel() {
        int shown = (int) (800 + rpm * 6200);
        rpmLabel.setText("الدوران التقريبي: " + shown + " دورة/د");
    }

    private void start() {
        int min = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int buf = Math.max(min, SR / 5);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(SR)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(buf).setTransferMode(AudioTrack.MODE_STREAM).build();
        } else {
            track = new AudioTrack(AudioManager.STREAM_MUSIC, SR, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, buf, AudioTrack.MODE_STREAM);
        }
        running = true;
        track.play();
        playBtn.setText("إيقاف");
        synth = new Thread(this::loop, "engine-synth");
        synth.start();
    }

    private void loop() {
        int chunk = SR / 20;                 // 50 ms chunks
        short[] out = new short[chunk];
        double phase = 0, phase2 = 0, phase3 = 0, smoothRpm = rpm, noiseState = 0;
        java.util.Random rnd = new java.util.Random();
        while (running) {
            smoothRpm += (rpm - smoothRpm) * 0.05;
            int p = profile;
            for (int i = 0; i < chunk; i++) {
                double base, s;
                if (p == 0) {                       // EV whine: high rising tone + soft hum
                    base = 180 + smoothRpm * 1400;
                    phase += 2 * Math.PI * base / SR;
                    phase2 += 2 * Math.PI * (base * 2.01) / SR;
                    s = 0.55 * Math.sin(phase) + 0.3 * Math.sin(phase2)
                            + 0.12 * Math.sin(phase * 0.5);
                } else if (p == 1) {                // sport: sawtooth harmonics, mid buzz
                    base = 70 + smoothRpm * 520;
                    phase += 2 * Math.PI * base / SR;
                    s = saw(phase) * 0.5 + saw(phase * 2) * 0.25 + saw(phase * 3) * 0.12;
                } else if (p == 2) {                // V8: low lumpy pulse + harmonics
                    base = 40 + smoothRpm * 240;
                    phase += 2 * Math.PI * base / SR;
                    phase2 += 2 * Math.PI * (base * 1.5) / SR;
                    double pulse = Math.pow(Math.max(0, Math.sin(phase)), 3);
                    s = pulse * 0.7 + 0.2 * saw(phase2) + 0.1 * Math.sin(phase * 4);
                } else {                            // turbine: tone + rising whoosh noise
                    base = 120 + smoothRpm * 900;
                    phase += 2 * Math.PI * base / SR;
                    noiseState = 0.98 * noiseState + 0.02 * (rnd.nextDouble() * 2 - 1);
                    s = 0.4 * Math.sin(phase) + (0.3 + smoothRpm * 0.4) * noiseState;
                }
                // engine load noise
                noiseState = 0.95 * noiseState + 0.05 * (rnd.nextDouble() * 2 - 1);
                s += noiseState * 0.08 * (0.4 + smoothRpm);
                double amp = 0.28 + smoothRpm * 0.55;
                int v = (int) (Math.max(-1, Math.min(1, s)) * amp * 32767);
                out[i] = (short) v;
                if (phase > 2 * Math.PI) phase -= 2 * Math.PI;
                if (phase2 > 2 * Math.PI) phase2 -= 2 * Math.PI;
                if (phase3 > 2 * Math.PI) phase3 -= 2 * Math.PI;
            }
            if (track != null) track.write(out, 0, chunk);
        }
    }

    private static double saw(double ph) {
        double t = (ph / (2 * Math.PI)) % 1.0;
        return 2 * t - 1;
    }

    private void stop() {
        running = false;
        try { if (synth != null) synth.join(300); } catch (InterruptedException ignored) { }
        if (track != null) { try { track.stop(); track.release(); } catch (Exception ignored) { } track = null; }
        playBtn.setText("تشغيل");
    }

    @Override protected void onPause() { super.onPause(); if (running) stop(); }
    @Override protected void onDestroy() { super.onDestroy(); running = false; }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
