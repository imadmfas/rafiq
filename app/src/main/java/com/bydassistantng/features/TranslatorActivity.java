package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

/**
 * مترجم — on-device translation via ML Kit. The first use of a language pair
 * downloads a small model over the internet; afterwards it works offline.
 */
public class TranslatorActivity extends Activity {

    private final String[] langNames = {"العربية", "الإنجليزية", "الكردية (سوراني)", "الفرنسية", "التركية", "الفارسية"};
    private final String[] langCodes = {TranslateLanguage.ARABIC, TranslateLanguage.ENGLISH,
            "ckb", TranslateLanguage.FRENCH, TranslateLanguage.TURKISH, TranslateLanguage.PERSIAN};

    private EditText input;
    private TextView output;
    private Spinner fromSpin, toSpin;
    private Button go;
    private Translator translator;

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
        title.setText("المترجم");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        LinearLayout pick = new LinearLayout(this);
        pick.setOrientation(LinearLayout.HORIZONTAL);
        pick.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(pick);
        fromSpin = new Spinner(this);
        toSpin = new Spinner(this);
        fromSpin.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, langNames));
        toSpin.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, langNames));
        fromSpin.setSelection(0);
        toSpin.setSelection(1);
        pick.addView(fromSpin, new LinearLayout.LayoutParams(0, -2, 1f));
        Button swap = new Button(this);
        swap.setText("⇄");
        pick.addView(swap, new LinearLayout.LayoutParams(-2, -2));
        pick.addView(toSpin, new LinearLayout.LayoutParams(0, -2, 1f));

        input = new EditText(this);
        input.setHint("اكتب النص هنا");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.rgb(120, 140, 160));
        input.setMinLines(3);
        input.setGravity(Gravity.TOP);
        root.addView(input);

        go = new Button(this);
        go.setText("ترجم");
        go.setBackgroundColor(Color.rgb(30, 90, 70));
        go.setTextColor(Color.WHITE);
        go.setTextSize(18);
        root.addView(go);

        output = new TextView(this);
        output.setTextSize(20);
        output.setTextColor(Color.rgb(120, 220, 170));
        output.setPadding(0, dp(16), 0, 0);
        output.setTextIsSelectable(true);
        root.addView(output);

        setContentView(root);

        swap.setOnClickListener(v -> {
            int a = fromSpin.getSelectedItemPosition(), c = toSpin.getSelectedItemPosition();
            fromSpin.setSelection(c); toSpin.setSelection(a);
        });
        go.setOnClickListener(v -> translate());
    }

    private void translate() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        String src = langCodes[fromSpin.getSelectedItemPosition()];
        String dst = langCodes[toSpin.getSelectedItemPosition()];
        if ("ckb".equals(src) || "ckb".equals(dst)) {
            output.setText("الكردية السورانية غير مدعومة في الترجمة دون إنترنت حاليًا؛ اختر لغة أخرى.");
            return;
        }
        if (src.equals(dst)) { output.setText(text); return; }
        output.setText("جارٍ التحضير…");
        go.setEnabled(false);
        if (translator != null) translator.close();
        TranslatorOptions opts = new TranslatorOptions.Builder()
                .setSourceLanguage(src).setTargetLanguage(dst).build();
        translator = Translation.getClient(opts);
        DownloadConditions cond = new DownloadConditions.Builder().build();
        translator.downloadModelIfNeeded(cond)
                .addOnSuccessListener(x -> translator.translate(text)
                        .addOnSuccessListener(res -> { output.setText(res); go.setEnabled(true); })
                        .addOnFailureListener(e -> { output.setText("تعذّرت الترجمة: " + e.getMessage()); go.setEnabled(true); }))
                .addOnFailureListener(e -> {
                    output.setText("تعذّر تنزيل حزمة اللغة. تأكّد من الاتصال بالإنترنت أول مرة.\n" + e.getMessage());
                    go.setEnabled(true);
                });
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (translator != null) translator.close();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
