package com.byd.airconditioning;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.LinearLayout;

public class Screen extends Activity {
    private static boolean on;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(40, 200, 40, 40);
        Button p = button(l, R.id.front_ac_power_id, "POWER");
        p.setSelected(on);
        p.setOnClickListener(v -> { on = !on; v.setSelected(on); ((Button) v).setText("POWER " + on); Log.i("FAKEAC", "power=" + on); });
        button(l, R.id.main_arrow_plus_img, "+").setOnClickListener(v -> Log.i("FAKEAC", "warmer"));
        button(l, R.id.main_arrow_minus_img, "-").setOnClickListener(v -> Log.i("FAKEAC", "cooler"));
        setContentView(l);
    }

    private Button button(LinearLayout l, int id, String text) { Button x = new Button(this); x.setId(id); x.setText(text); l.addView(x); return x; }
}
