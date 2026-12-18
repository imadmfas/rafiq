package com.bydassistantng.features;

import android.Manifest;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.MediaStoreOutputOptions;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.text.SimpleDateFormat;
import java.util.Locale;

/**
 * مسجّل الطريق (DVR) — a dashcam: live preview and video recording saved to the
 * gallery, with an elapsed-time overlay. Uses CameraX; needs camera + microphone.
 */
public class DvrActivity extends ComponentActivity {

    private PreviewView previewView;
    private VideoCapture<Recorder> videoCapture;
    private Recording recording;
    private Button recBtn;
    private TextView timer, status;
    private long startMs;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        previewView = new PreviewView(this);
        root.addView(previewView, new FrameLayout.LayoutParams(-1, -1));

        timer = new TextView(this);
        timer.setTextColor(Color.rgb(255, 90, 80)); timer.setTextSize(20);
        int pad = dp(10); timer.setPadding(pad, pad, pad, pad);
        timer.setBackgroundColor(0x66000000);
        root.addView(timer, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END));

        status = new TextView(this);
        status.setTextColor(Color.WHITE); status.setPadding(pad, pad, pad, pad);
        root.addView(status, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));

        recBtn = new Button(this);
        recBtn.setText("● بدء التسجيل");
        recBtn.setTextColor(Color.WHITE); recBtn.setBackgroundColor(Color.rgb(150, 30, 30));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        int m = dp(10); blp.setMargins(m, m, m, m);
        root.addView(recBtn, blp);

        setContentView(root);
        recBtn.setOnClickListener(v -> { if (recording == null) startRecording(); else stopRecording(); });

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, 23);
        else startCamera();
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        boolean ok = r.length > 0;
        for (int x : r) if (x != PackageManager.PERMISSION_GRANTED) ok = false;
        if (rc == 23 && ok) startCamera();
        else status.setText("يلزم إذن الكاميرا والميكروفون");
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> f = ProcessCameraProvider.getInstance(this);
        f.addListener(() -> {
            try {
                ProcessCameraProvider provider = f.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                Recorder recorder = new Recorder.Builder()
                        .setQualitySelector(QualitySelector.from(Quality.HD)).build();
                videoCapture = VideoCapture.withOutput(recorder);
                provider.unbindAll();
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, videoCapture);
                status.setText("");
            } catch (Exception e) {
                status.setText("تعذّر تشغيل الكاميرا: " + e.getMessage());
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @SuppressWarnings("MissingPermission")
    private void startRecording() {
        if (videoCapture == null) return;
        String name = "BYD_DVR_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new java.util.Date());
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.Video.Media.DISPLAY_NAME, name + ".mp4");
        cv.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        cv.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/BYDMosul");
        MediaStoreOutputOptions out = new MediaStoreOutputOptions.Builder(
                getContentResolver(), MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
                .setContentValues(cv).build();
        recording = videoCapture.getOutput()
                .prepareRecording(this, out)
                .withAudioEnabled()
                .start(ContextCompat.getMainExecutor(this), event -> {
                    if (event instanceof VideoRecordEvent.Start) {
                        startMs = SystemClock.elapsedRealtime();
                        recBtn.setText("■ إيقاف");
                        h.post(tick);
                    } else if (event instanceof VideoRecordEvent.Finalize) {
                        h.removeCallbacks(tick);
                        timer.setText("");
                        recBtn.setText("● بدء التسجيل");
                        if (((VideoRecordEvent.Finalize) event).hasError())
                            Toast.makeText(this, "خطأ في التسجيل", Toast.LENGTH_LONG).show();
                        else Toast.makeText(this, "حُفظ المقطع في المعرض", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void stopRecording() {
        if (recording != null) { recording.stop(); recording = null; }
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            long s = (SystemClock.elapsedRealtime() - startMs) / 1000;
            timer.setText(String.format(Locale.US, "● %02d:%02d", s / 60, s % 60));
            h.postDelayed(this, 500);
        }
    };

    @Override protected void onStop() {
        super.onStop();
        stopRecording();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
