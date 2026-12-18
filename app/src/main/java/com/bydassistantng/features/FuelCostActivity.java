package com.bydassistantng.features;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * حاسبة تكلفة الوقود — enter trip distance, fuel consumption (L/100km) and fuel
 * price; get the fuel needed and the trip cost. Values are saved. Self-contained.
 */
public class FuelCostActivity extends Activity {

    private SharedPreferences prefs;
    private EditText dist, cons, price;
    private TextView result;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("fuel", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("حاسبة تكلفة الوقود");
        title.setTextColor(Color.WHITE); title.setTextSize(23); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        dist = field("مسافة الرحلة (كم)", "dist", "100");
        cons = field("الاستهلاك (لتر/100كم)", "cons", "8");
        price = field("سعر اللتر (د.ع)", "price", "850");
        root.addView(dist); root.addView(cons); root.addView(price);

        result = new TextView(this);
        result.setTextColor(Color.rgb(120, 220, 170)); result.setTextSize(22); result.setTypeface(Typeface.DEFAULT_BOLD);
        result.setGravity(Gravity.CENTER); result.setPadding(0, UiTheme.dp(this,24), 0, 0);
        root.addView(result);

        setContentView(root);
        TextWatcher w = new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){ compute(); }
            public void afterTextChanged(Editable s){}
        };
        dist.addTextChangedListener(w); cons.addTextChangedListener(w); price.addTextChangedListener(w);
        compute();
    }

    private EditText field(String hint, String key, String def) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setTextColor(Color.WHITE); e.setHintTextColor(Color.rgb(120,140,160));
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setText(prefs.getString(key, def));
        e.setTag(key);
        return e;
    }

    private void compute() {
        double d = parse(dist), c = parse(cons), p = parse(price);
        prefs.edit().putString("dist", dist.getText().toString())
                .putString("cons", cons.getText().toString())
                .putString("price", price.getText().toString()).apply();
        double liters = d * c / 100.0;
        double cost = liters * p;
        result.setText(String.format("الوقود اللازم: %.1f لتر\nالتكلفة: %,.0f د.ع", liters, cost));
    }

    private double parse(EditText e) {
        try { return Double.parseDouble(e.getText().toString().trim()); } catch (Exception x) { return 0; }
    }
}
