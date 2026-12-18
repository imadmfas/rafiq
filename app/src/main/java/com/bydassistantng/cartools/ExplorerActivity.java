package com.bydassistantng.cartools;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Lets the tester call any discovered BYD framework method by hand and records
 * the outcome, so that real control commands are built on what each DiLink
 * generation actually accepts.
 */
public class ExplorerActivity extends Activity {

    private final List<Method> all = new ArrayList<>();
    private final List<Method> shown = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private String currentClass;
    private TextView out;
    private EditText filter;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 22, 28));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView warn = new TextView(this);
        warn.setText("مستكشف الأوامر — نفّذ أوامر الضبط (set/start/stop/open/close) والسيارة متوقفة تمامًا.");
        warn.setTextSize(18);
        warn.setTextColor(Color.rgb(255, 200, 120));
        root.addView(warn);

        Spinner classes = new Spinner(this);
        List<String> labels = new ArrayList<>();
        for (String c : Probe.CLASSES) {
            labels.add(c.substring(c.lastIndexOf('.') + 1) + (Probe.DEVICES.get(c) == null ? "  (بلا نسخة)" : ""));
        }
        ArrayAdapter<String> ca = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        ca.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        classes.setAdapter(ca);
        root.addView(classes);

        filter = new EditText(this);
        filter.setHint("تصفية بأحرف من اسم الأمر، مثل: temp أو window أو wind");
        filter.setSingleLine(true);
        filter.setTextColor(Color.WHITE);
        filter.setHintTextColor(Color.GRAY);
        filter.setTextDirection(View.TEXT_DIRECTION_LTR);
        root.addView(filter);

        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);
        split.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        ListView list = new ListView(this);
        adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, new ArrayList<String>()) {
            @Override
            public View getView(int pos, View cv, android.view.ViewGroup parent) {
                TextView t = (TextView) super.getView(pos, cv, parent);
                t.setTextColor(Color.rgb(220, 230, 235));
                t.setTypeface(Typeface.MONOSPACE);
                t.setTextSize(15);
                t.setTextDirection(View.TEXT_DIRECTION_LTR);
                t.setGravity(Gravity.LEFT);
                return t;
            }
        };
        list.setAdapter(adapter);
        split.addView(list, new LinearLayout.LayoutParams(0, -1, 3f));

        ScrollView sv = new ScrollView(this);
        out = new TextView(this);
        out.setTextSize(14);
        out.setTypeface(Typeface.MONOSPACE);
        out.setTextColor(Color.rgb(140, 220, 200));
        out.setTextDirection(View.TEXT_DIRECTION_LTR);
        out.setGravity(Gravity.LEFT);
        out.setPadding(pad, 0, 0, 0);
        out.setTextIsSelectable(true);
        sv.addView(out);
        split.addView(sv, new LinearLayout.LayoutParams(0, -1, 2f));
        root.addView(split, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        classes.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                currentClass = Probe.CLASSES.get(pos);
                all.clear();
                try {
                    all.addAll(Probe.sortedMethods(Class.forName(currentClass)));
                } catch (Throwable ignored) { }
                applyFilter();
            }

            public void onNothingSelected(AdapterView<?> p) { }
        });
        filter.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) { }
            public void onTextChanged(CharSequence s, int a, int b2, int c) { }
            public void afterTextChanged(Editable e) { applyFilter(); }
        });
        list.setOnItemClickListener((p, v, pos, id) -> ask(shown.get(pos)));
    }

    private void applyFilter() {
        String f = filter.getText().toString().trim().toLowerCase();
        shown.clear();
        adapter.clear();
        for (Method m : all) {
            if (f.isEmpty() || m.getName().toLowerCase().contains(f)) {
                shown.add(m);
                adapter.add(Probe.signature(m));
            }
        }
        adapter.notifyDataSetChanged();
    }

    private void ask(final Method m) {
        final Class<?>[] ps = m.getParameterTypes();
        for (Class<?> p : ps) {
            if (!supported(p)) {
                log(Probe.signature(m) + "\n  -> parameter type " + p.getSimpleName() + " is not supported by the explorer\n");
                return;
            }
        }
        final boolean reader = ps.length == 0 && Probe.isSafeGetter(m);
        if (reader) {
            invoke(m, new Object[0], "");
            return;
        }
        final EditText in = new EditText(this);
        in.setTextDirection(View.TEXT_DIRECTION_LTR);
        in.setSingleLine(true);
        in.setHint(ps.length == 0 ? "لا معاملات" : "القيم مفصولة بفواصل، مثل: 1, 22");
        in.setEnabled(ps.length > 0);
        new AlertDialog.Builder(this)
                .setTitle(Probe.signature(m))
                .setMessage("هذا الأمر قد يغيّر حالة السيارة. هل السيارة متوقفة؟")
                .setView(in)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("نفّذ", (d, w) -> {
                    String raw = in.getText().toString();
                    try {
                        invoke(m, parse(ps, raw), raw);
                    } catch (Throwable t) {
                        log(Probe.signature(m) + " [" + raw + "]\n  -> bad arguments: " + t.getMessage() + "\n");
                    }
                })
                .show();
    }

    private void invoke(final Method m, final Object[] args, final String raw) {
        final Object target = Modifier.isStatic(m.getModifiers()) ? null : Probe.DEVICES.get(currentClass);
        if (target == null && !Modifier.isStatic(m.getModifiers())) {
            log(Probe.signature(m) + "\n  -> no instance of this class on this car\n");
            return;
        }
        new Thread(() -> {
            String res;
            try {
                Object v = m.invoke(target, args);
                res = m.getReturnType() == void.class ? "done (void)" : "returned " + Probe.valueToString(v);
            } catch (InvocationTargetException e) {
                res = "THROWS " + e.getCause();
            } catch (Throwable t) {
                res = "ERROR " + t;
            }
            final String line = Probe.signature(m) + (raw.isEmpty() ? "" : " [" + raw + "]") + "\n  -> " + res + "\n";
            runOnUiThread(() -> log(line));
        }, "invoke").start();
    }

    private void log(String line) {
        String stamped = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + " "
                + (currentClass == null ? "" : currentClass.substring(currentClass.lastIndexOf('.') + 1) + ".") + line;
        synchronized (CarToolsActivity.actionLog) {
            CarToolsActivity.actionLog.append(stamped);
        }
        out.setText(stamped + "\n" + out.getText());
    }

    private static boolean supported(Class<?> p) {
        return p == int.class || p == long.class || p == float.class || p == double.class
                || p == boolean.class || p == byte.class || p == short.class || p == String.class;
    }

    private static Object[] parse(Class<?>[] ps, String raw) {
        String[] parts = ps.length == 0 ? new String[0] : raw.split(",", -1);
        if (parts.length != ps.length) {
            throw new IllegalArgumentException("expected " + ps.length + " value(s)");
        }
        Object[] out = new Object[ps.length];
        for (int i = 0; i < ps.length; i++) {
            String s = parts[i].trim();
            Class<?> p = ps[i];
            if (p == int.class) out[i] = Integer.decode(s);
            else if (p == long.class) out[i] = Long.decode(s);
            else if (p == short.class) out[i] = Short.decode(s);
            else if (p == byte.class) out[i] = Byte.decode(s);
            else if (p == float.class) out[i] = Float.parseFloat(s);
            else if (p == double.class) out[i] = Double.parseDouble(s);
            else if (p == boolean.class) out[i] = s.equals("1") || s.equalsIgnoreCase("true");
            else out[i] = s;
        }
        return out;
    }
}
