package com.bydassistantng.features;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;

/**
 * Synthesized UI sounds (no audio files): a short click for taps and a two-note
 * confirm chime for startup. Respects the theme's sound on/off flag.
 */
public final class UiSound {
    private UiSound() {}
    private static final int SR = 44100;

    public static void click(Context c) {
        if (!UiTheme.soundOn(c)) return;
        playTone(new double[]{2000}, 45, 0.35);
    }

    public static void confirm(Context c) {
        if (!UiTheme.soundOn(c)) return;
        playTone(new double[]{880, 1320}, 160, 0.4);
    }

    /** Play a short tone (one or two sequential frequencies) with an exponential decay envelope. */
    private static void playTone(double[] freqs, int msEach, double amp) {
        new Thread(() -> {
            try {
                int total = 0;
                short[][] parts = new short[freqs.length][];
                for (int f = 0; f < freqs.length; f++) {
                    int n = SR * msEach / 1000;
                    short[] buf = new short[n];
                    for (int i = 0; i < n; i++) {
                        double env = Math.exp(-5.0 * i / n);
                        double s = Math.sin(2 * Math.PI * freqs[f] * i / SR) * env * amp;
                        buf[i] = (short) (s * 32767);
                    }
                    parts[f] = buf; total += n;
                }
                short[] all = new short[total];
                int off = 0;
                for (short[] part : parts) { System.arraycopy(part, 0, all, off, part.length); off += part.length; }

                AudioTrack tr;
                int bytes = all.length * 2;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    tr = new AudioTrack.Builder()
                            .setAudioFormat(new AudioFormat.Builder().setSampleRate(SR)
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                            .setBufferSizeInBytes(bytes)
                            .setTransferMode(AudioTrack.MODE_STATIC).build();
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
        }).start();
    }
}
