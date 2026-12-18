package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * محوّل العملات — live exchange rates from the free open.er-api.com (no key).
 * Includes the Iraqi dinar. Needs internet; rates are cached for offline reuse.
 */
public class CurrencyActivity extends Activity {

    private final String[] codes = {"USD", "IQD", "EUR", "SAR", "AED", "TRY", "GBP", "KWD", "JOD", "EGP", "QAR", "IRR"};
    private final String[] names = {"دولار أمريكي", "دينار عراقي", "يورو", "ريال سعودي", "درهم إماراتي",
            "ليرة تركية", "جنيه إسترليني", "دينار كويتي", "دينار أردني", "جنيه مصري", "ريال قطري", "ريال إيراني"};
    private final Map<String, Double> rates = new HashMap<>(); // per 1 USD
    private Spinner fromSpin, toSpin;
    private EditText amount;
    private TextView result, status;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("محوّل العملات");
        title.setTextColor(Color.WHITE); title.setTextSize(23); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        amount = new EditText(this);
        amount.setHint("المبلغ"); amount.setTextColor(Color.WHITE); amount.setHintTextColor(Color.rgb(120,140,160));
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amount.setText("1");
        root.addView(amount);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(row);
        fromSpin = new Spinner(this); toSpin = new Spinner(this);
        fromSpin.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names));
        toSpin.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names));
        fromSpin.setSelection(0); toSpin.setSelection(1);
        row.addView(fromSpin, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView arrow = new TextView(this); arrow.setText("←"); arrow.setTextColor(Color.WHITE); arrow.setTextSize(22);
        row.addView(arrow);
        row.addView(toSpin, new LinearLayout.LayoutParams(0, -2, 1f));

        result = new TextView(this);
        result.setTextColor(Color.rgb(120, 220, 170)); result.setTextSize(30); result.setTypeface(Typeface.DEFAULT_BOLD);
        result.setGravity(Gravity.CENTER); result.setPadding(0, UiTheme.dp(this,20), 0, 0);
        root.addView(result);

        status = new TextView(this);
        status.setTextColor(Color.rgb(160,180,200)); status.setGravity(Gravity.CENTER);
        status.setPadding(0, UiTheme.dp(this,12), 0, 0);
        root.addView(status);

        setContentView(root);

        AdapterView.OnItemSelectedListener re = new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { convert(); }
            public void onNothingSelected(AdapterView<?> p) { }
        };
        fromSpin.setOnItemSelectedListener(re); toSpin.setOnItemSelectedListener(re);
        amount.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){ convert(); }
            public void afterTextChanged(Editable s){}
        });

        loadCache();
        fetchRates();
    }

    private void fetchRates() {
        status.setText("جارٍ جلب الأسعار…");
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL("https://open.er-api.com/v6/latest/USD").openConnection();
                c.setConnectTimeout(12000); c.setReadTimeout(12000);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                    String line; while ((line = br.readLine()) != null) sb.append(line);
                }
                JSONObject o = new JSONObject(sb.toString());
                JSONObject r = o.getJSONObject("rates");
                for (String code : codes) if (r.has(code)) rates.put(code, r.getDouble(code));
                getSharedPreferences("fx", MODE_PRIVATE).edit().putString("rates", r.toString()).apply();
                ui.post(() -> { status.setText("أحدث الأسعار (مصدر: open.er-api.com)"); convert(); });
            } catch (Exception e) {
                ui.post(() -> status.setText(rates.isEmpty() ? "تعذّر جلب الأسعار — تأكّد من الإنترنت" : "تُعرض أسعار محفوظة مسبقًا"));
            }
        }).start();
    }

    private void loadCache() {
        try {
            JSONObject r = new JSONObject(getSharedPreferences("fx", MODE_PRIVATE).getString("rates", "{}"));
            for (String code : codes) if (r.has(code)) rates.put(code, r.getDouble(code));
        } catch (Exception ignored) { }
    }

    private void convert() {
        if (rates.isEmpty()) return;
        String f = codes[fromSpin.getSelectedItemPosition()], t = codes[toSpin.getSelectedItemPosition()];
        Double rf = rates.get(f), rt = rates.get(t);
        if (rf == null || rt == null) return;
        double amt;
        try { amt = Double.parseDouble(amount.getText().toString().trim()); } catch (Exception e) { result.setText(""); return; }
        double usd = amt / rf;      // to USD
        double out = usd * rt;      // to target
        result.setText(String.format("%,.2f %s", out, names[toSpin.getSelectedItemPosition()]));
    }
}
