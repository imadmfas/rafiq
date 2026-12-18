package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

/**
 * المتصفّح — a simple in-app web browser (WebView). Accepts an optional "url"
 * intent extra so other screens (TV links) can open a page directly.
 */
public class WebBrowserActivity extends Activity {

    private WebView web;
    private EditText bar;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(UiTheme.contentBg(this));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        int pad = UiTheme.dp(this, 6);
        top.setPadding(pad, pad, pad, pad);

        Button back = new Button(this); back.setText("◀");
        bar = new EditText(this);
        bar.setHint("أدخل عنوانًا أو بحثًا");
        bar.setTextColor(Color.WHITE); bar.setHintTextColor(Color.rgb(120,140,160));
        bar.setSingleLine(true);
        bar.setImeOptions(EditorInfo.IME_ACTION_GO);
        Button go = new Button(this); go.setText("اذهب");
        top.addView(back);
        top.addView(bar, new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(go);
        root.addView(top);

        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setBuiltInZoomControls(true);
        ws.setDisplayZoomControls(false);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        go.setOnClickListener(v -> load(bar.getText().toString()));
        bar.setOnEditorActionListener((v, a, e) -> { load(bar.getText().toString()); return true; });
        back.setOnClickListener(v -> { if (web.canGoBack()) web.goBack(); else finish(); });

        String url = getIntent() != null ? getIntent().getStringExtra("url") : null;
        load(url != null ? url : "https://www.google.com");
    }

    private void load(String s) {
        s = s.trim();
        if (s.isEmpty()) return;
        if (!s.matches("^https?://.*")) {
            if (s.contains(".") && !s.contains(" ")) s = "https://" + s;
            else s = "https://www.google.com/search?q=" + android.net.Uri.encode(s);
        }
        bar.setText(s);
        web.loadUrl(s);
    }

    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }
    @Override protected void onDestroy() { super.onDestroy(); if (web != null) web.destroy(); }
}
