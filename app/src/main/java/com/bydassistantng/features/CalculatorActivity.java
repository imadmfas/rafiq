package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** الحاسبة — a simple on-screen calculator with a safe expression evaluator. */
public class CalculatorActivity extends Activity {

    private final StringBuilder expr = new StringBuilder();
    private TextView display, result;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 18, 28));
        int pad = dp(12);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("الحاسبة");
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(title);

        display = new TextView(this);
        display.setTextColor(Color.WHITE);
        display.setTextSize(34);
        display.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        display.setMinHeight(dp(60));
        root.addView(display);

        result = new TextView(this);
        result.setTextColor(Color.rgb(120, 220, 170));
        result.setTextSize(24);
        result.setGravity(Gravity.END);
        result.setMinHeight(dp(40));
        root.addView(result);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1f));

        String[] keys = {"7","8","9","÷","4","5","6","×","1","2","3","-","0",".","=","+","C","( )","⌫",""};
        int cols = 4;
        int gw = (getResources().getDisplayMetrics().widthPixels - dp(12) * 2) / cols;
        for (String k : keys) {
            if (k.isEmpty()) { // merge: make + taller is complex; just place empty filler
                View filler = new View(this);
                GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
                lp.width = gw - dp(6); lp.height = dp(64); lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                filler.setLayoutParams(lp);
                grid.addView(filler);
                continue;
            }
            Button btn = new Button(this);
            btn.setText(k);
            btn.setTextSize(22);
            boolean op = "÷×-+=".contains(k);
            btn.setBackgroundColor(op ? Color.rgb(30, 90, 70) : "C⌫( )".contains(k) ? Color.rgb(70, 40, 40) : Color.rgb(30, 42, 56));
            btn.setTextColor(Color.WHITE);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = gw - dp(6); lp.height = dp(64); lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> onKey(k));
            grid.addView(btn);
        }
        setContentView(root);
    }

    private void onKey(String k) {
        switch (k) {
            case "C": expr.setLength(0); result.setText(""); break;
            case "⌫": if (expr.length() > 0) expr.setLength(expr.length() - 1); break;
            case "( )": expr.append(balancedParen()); break;
            case "=": compute(true); return;
            case "÷": expr.append('/'); break;
            case "×": expr.append('*'); break;
            default: expr.append(k);
        }
        display.setText(pretty());
        compute(false);
    }

    private char balancedParen() {
        int open = 0;
        for (int i = 0; i < expr.length(); i++) { if (expr.charAt(i) == '(') open++; else if (expr.charAt(i) == ')') open--; }
        char last = expr.length() > 0 ? expr.charAt(expr.length() - 1) : '(';
        return (open > 0 && (Character.isDigit(last) || last == ')')) ? ')' : '(';
    }

    private String pretty() {
        return expr.toString().replace('/', '÷').replace('*', '×');
    }

    private void compute(boolean commit) {
        try {
            double v = new Eval(expr.toString()).parse();
            String s = (v == Math.floor(v) && !Double.isInfinite(v)) ? String.valueOf((long) v) : String.valueOf(v);
            result.setText("= " + s);
            if (commit) { expr.setLength(0); expr.append(s); display.setText(pretty()); }
        } catch (Exception e) {
            if (commit) result.setText("خطأ في التعبير");
        }
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    /** Tiny recursive-descent evaluator for + - * / and parentheses. No eval, no reflection. */
    private static class Eval {
        private final String s; private int pos = -1, ch;
        Eval(String s) { this.s = s; }
        void next() { ch = (++pos < s.length()) ? s.charAt(pos) : -1; }
        boolean eat(int c) { while (ch == ' ') next(); if (ch == c) { next(); return true; } return false; }
        double parse() {
            next();
            double x = expr();
            if (pos < s.length()) throw new RuntimeException("bad");
            return x;
        }
        double expr() {
            double x = term();
            for (;;) { if (eat('+')) x += term(); else if (eat('-')) x -= term(); else return x; }
        }
        double term() {
            double x = factor();
            for (;;) { if (eat('*')) x *= factor(); else if (eat('/')) x /= factor(); else return x; }
        }
        double factor() {
            if (eat('+')) return factor();
            if (eat('-')) return -factor();
            double x; int start = pos;
            if (eat('(')) { x = expr(); eat(')'); }
            else {
                while ((ch >= '0' && ch <= '9') || ch == '.') next();
                x = Double.parseDouble(s.substring(start, pos));
            }
            return x;
        }
    }
}
