package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

/** محوّل الوحدات — offline conversions for length, weight, temperature, speed, area. */
public class UnitConverterActivity extends Activity {

    // category → unit names and their factor to a base unit (temperature handled specially)
    private final String[] categories = {"الطول", "الوزن", "السرعة", "المساحة", "الحرارة"};
    private final String[][] unitNames = {
            {"متر", "كيلومتر", "سنتيمتر", "ميل", "قدم", "بوصة"},
            {"كيلوغرام", "غرام", "طن", "رطل (باوند)", "أونصة"},
            {"كم/س", "متر/ث", "ميل/س", "عقدة"},
            {"متر مربع", "كيلومتر مربع", "هكتار", "قدم مربع", "دونم عراقي"},
            {"سيليزية °C", "فهرنهايت °F", "كلفن K"},
    };
    private final double[][] factors = {
            {1, 1000, 0.01, 1609.344, 0.3048, 0.0254},
            {1, 0.001, 1000, 0.45359237, 0.0283495},
            {1, 3.6, 1.609344, 1.852},
            {1, 1_000_000, 10000, 0.092903, 2500}, // دونم عراقي ≈ 2500 م²
    };

    private int cat;
    private Spinner catSpin, fromSpin, toSpin;
    private EditText input;
    private TextView output;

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
        title.setText("محوّل الوحدات");
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        catSpin = new Spinner(this);
        catSpin.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, categories));
        root.addView(catSpin);

        input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        input.setTextColor(Color.WHITE);
        input.setHint("القيمة");
        input.setHintTextColor(Color.rgb(120, 140, 160));
        root.addView(input);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(row);
        fromSpin = new Spinner(this); toSpin = new Spinner(this);
        row.addView(fromSpin, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView arrow = new TextView(this); arrow.setText("←"); arrow.setTextColor(Color.WHITE); arrow.setTextSize(22);
        row.addView(arrow);
        row.addView(toSpin, new LinearLayout.LayoutParams(0, -2, 1f));

        output = new TextView(this);
        output.setTextColor(Color.rgb(120, 220, 170));
        output.setTextSize(26);
        output.setPadding(0, dp(20), 0, 0);
        root.addView(output);

        setContentView(root);
        setCategory(0);

        catSpin.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { setCategory(pos); }
            public void onNothingSelected(AdapterView<?> p) { }
        });
        AdapterView.OnItemSelectedListener recompute = new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { convert(); }
            public void onNothingSelected(AdapterView<?> p) { }
        };
        fromSpin.setOnItemSelectedListener(recompute);
        toSpin.setOnItemSelectedListener(recompute);
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { convert(); }
            public void afterTextChanged(Editable s) { }
        });
    }

    private void setCategory(int c) {
        cat = c;
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, unitNames[c]);
        fromSpin.setAdapter(a);
        toSpin.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, unitNames[c]));
        fromSpin.setSelection(0);
        toSpin.setSelection(Math.min(1, unitNames[c].length - 1));
        convert();
    }

    private void convert() {
        String t = input.getText().toString().trim();
        if (t.isEmpty() || t.equals("-") || t.equals(".")) { output.setText(""); return; }
        double val;
        try { val = Double.parseDouble(t); } catch (NumberFormatException e) { output.setText(""); return; }
        int f = fromSpin.getSelectedItemPosition(), to = toSpin.getSelectedItemPosition();
        double res;
        if (cat == 4) res = temp(val, f, to);
        else { double base = val * factors[cat][f]; res = base / factors[cat][to]; }
        String s = (Math.abs(res) >= 1e-6 && res == Math.floor(res)) ? String.valueOf((long) res)
                : String.format("%.6g", res);
        output.setText(s + "  " + unitNames[cat][to]);
    }

    private double temp(double v, int f, int to) {
        double c; // to Celsius
        switch (f) { case 1: c = (v - 32) * 5 / 9; break; case 2: c = v - 273.15; break; default: c = v; }
        switch (to) { case 1: return c * 9 / 5 + 32; case 2: return c + 273.15; default: return c; }
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
