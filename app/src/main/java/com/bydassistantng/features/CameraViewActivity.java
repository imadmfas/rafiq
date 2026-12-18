package com.bydassistantng.features;

import android.Manifest;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.text.SimpleDateFormat;
import java.util.Locale;

/**
 * الكاميرا — a live camera preview with photo capture (front/rear). Photos are
 * saved to the device gallery. Uses CameraX; needs the camera permission.
 */
public class CameraViewActivity extends ComponentActivity {

    private PreviewView previewView;
    private ImageCapture imageCapture;
    private int lensFacing = CameraSelector.LENS_FACING_BACK;
    private TextView status;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        previewView = new PreviewView(this);
        root.addView(previewView, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bar.setGravity(Gravity.CENTER);
        int pad = dp(10); bar.setPadding(pad, pad, pad, pad);
        bar.setBackgroundColor(0x88000000);
        Button shot = btn("📷 التقاط");
        Button flip = btn("🔄 تبديل");
        bar.addView(shot); bar.addView(flip);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        root.addView(bar, blp);

        status = new TextView(this);
        status.setTextColor(Color.WHITE); status.setPadding(pad, pad, pad, pad);
        status.setBackgroundColor(0x66000000);
        root.addView(status, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));

        setContentView(root);

        shot.setOnClickListener(v -> takePhoto());
        flip.setOnClickListener(v -> {
            lensFacing = (lensFacing == CameraSelector.LENS_FACING_BACK)
                    ? CameraSelector.LENS_FACING_FRONT : CameraSelector.LENS_FACING_BACK;
            startCamera();
        });

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 21);
        else startCamera();
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (rc == 21 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) startCamera();
        else status.setText("يلزم إذن الكاميرا");
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> f = ProcessCameraProvider.getInstance(this);
        f.addListener(() -> {
            try {
                ProcessCameraProvider provider = f.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                imageCapture = new ImageCapture.Builder().build();
                CameraSelector sel = new CameraSelector.Builder().requireLensFacing(lensFacing).build();
                provider.unbindAll();
                provider.bindToLifecycle(this, sel, preview, imageCapture);
                status.setText("");
            } catch (Exception e) {
                status.setText("تعذّر تشغيل الكاميرا: " + e.getMessage());
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void takePhoto() {
        if (imageCapture == null) return;
        String name = "BYD_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new java.util.Date());
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.Images.Media.DISPLAY_NAME, name + ".jpg");
        cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        cv.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/BYDMosul");
        ImageCapture.OutputFileOptions opts = new ImageCapture.OutputFileOptions.Builder(
                getContentResolver(), MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv).build();
        imageCapture.takePicture(opts, ContextCompat.getMainExecutor(this),
                new ImageCapture.OnImageSavedCallback() {
                    public void onImageSaved(ImageCapture.OutputFileResults o) {
                        Toast.makeText(CameraViewActivity.this, "حُفظت الصورة في المعرض", Toast.LENGTH_SHORT).show();
                        UiSound.click(CameraViewActivity.this);
                    }
                    public void onError(ImageCaptureException e) {
                        Toast.makeText(CameraViewActivity.this, "تعذّر الحفظ: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
    }

    private Button btn(String s) {
        Button b = new Button(this); b.setText(s); b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.rgb(30, 90, 70));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(dp(6), 0, dp(6), 0); b.setLayoutParams(lp);
        return b;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
