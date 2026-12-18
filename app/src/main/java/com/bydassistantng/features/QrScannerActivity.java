package com.bydassistantng.features;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;

/**
 * قارئ رمز QR — scans QR codes and barcodes with the camera (on-device ML Kit).
 * Shows the result and opens links or dials numbers. Needs the camera permission.
 */
public class QrScannerActivity extends ComponentActivity {

    private PreviewView previewView;
    private TextView result;
    private BarcodeScanner scanner;
    private String lastValue;
    private boolean handled;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        previewView = new PreviewView(this);
        root.addView(previewView, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bottom.setBackgroundColor(0xAA000000);
        int pad = dp(14); bottom.setPadding(pad, pad, pad, pad);
        result = new TextView(this);
        result.setTextColor(Color.WHITE); result.setTextSize(16);
        result.setText("وجّه الكاميرا نحو رمز QR");
        bottom.addView(result);
        Button open = new Button(this); open.setText("فتح / إجراء");
        open.setTextColor(Color.WHITE); open.setBackgroundColor(Color.rgb(30,90,70));
        bottom.addView(open);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        root.addView(bottom, blp);
        setContentView(root);

        open.setOnClickListener(v -> act());
        scanner = BarcodeScanning.getClient();

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 35);
        else startCamera();
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (rc == 35 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) startCamera();
        else result.setText("يلزم إذن الكاميرا");
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> f = ProcessCameraProvider.getInstance(this);
        f.addListener(() -> {
            try {
                ProcessCameraProvider provider = f.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setTargetResolution(new Size(1280, 720))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
                analysis.setAnalyzer(ContextCompat.getMainExecutor(this), this::analyze);
                provider.unbindAll();
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis);
            } catch (Exception e) { result.setText("تعذّر تشغيل الكاميرا"); }
        }, ContextCompat.getMainExecutor(this));
    }

    @androidx.camera.core.ExperimentalGetImage
    private void analyze(ImageProxy proxy) {
        if (proxy.getImage() == null) { proxy.close(); return; }
        InputImage img = InputImage.fromMediaImage(proxy.getImage(), proxy.getImageInfo().getRotationDegrees());
        scanner.process(img)
                .addOnSuccessListener(codes -> {
                    for (Barcode c : codes) {
                        String v = c.getRawValue();
                        if (v != null && !v.equals(lastValue)) {
                            lastValue = v; handled = false;
                            result.setText(v);
                            UiSound.confirm(this);
                        }
                    }
                })
                .addOnCompleteListener(t -> proxy.close());
    }

    private void act() {
        if (lastValue == null || handled) return;
        handled = true;
        try {
            String v = lastValue.trim();
            Intent i;
            if (v.matches("^https?://.*")) i = new Intent(Intent.ACTION_VIEW, Uri.parse(v));
            else if (v.matches("^tel:.*|^\\+?[0-9]{5,}$")) i = new Intent(Intent.ACTION_DIAL, Uri.parse(v.startsWith("tel:") ? v : "tel:" + v));
            else i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(v)));
            startActivity(i);
        } catch (Exception ignored) { }
    }

    @Override protected void onDestroy() { super.onDestroy(); if (scanner != null) scanner.close(); }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
