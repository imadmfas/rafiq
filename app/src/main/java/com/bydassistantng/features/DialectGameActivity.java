package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * لعبة اللهجة العراقية — guess the Modern-Standard-Arabic meaning of a common
 * Iraqi-dialect word from four choices. Self-contained; a light, family game.
 */
public class DialectGameActivity extends Activity {

    // word, correct meaning
    private final String[][] bank = {
            {"شلونك", "كيف حالك"},
            {"شكو ماكو", "ما الأخبار"},
            {"هواية", "كثير"},
            {"زين", "جيّد"},
            {"اكو", "يوجد"},
            {"ماكو", "لا يوجد"},
            {"شنو", "ماذا"},
            {"وين", "أين"},
            {"هسّه", "الآن"},
            {"باچر", "غدًا"},
            {"خوش", "جيّد / ممتاز"},
            {"شگد", "كم المقدار"},
            {"گاعد", "يجلس"},
            {"يمعوّد", "نداء مودّة"},
    };
    private final String[] pool = {"كيف حالك", "ما الأخبار", "كثير", "جيّد", "يوجد", "لا يوجد",
            "ماذا", "أين", "الآن", "غدًا", "ممتاز", "كم المقدار", "يجلس", "نداء مودّة",
            "أمس", "قليل", "سيّئ", "من", "متى", "هنا", "هناك", "يمشي"};

    private int qIndex, score;
    private final List<Integer> order = new ArrayList<>();
    private TextView word, scoreView, feedback;
    private final Button[] opts = new Button[4];

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        for (int i = 0; i < bank.length; i++) order.add(i);
        Collections.shuffle(order);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("لعبة اللهجة العراقية");
        title.setTextColor(Color.WHITE); title.setTextSize(22); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        scoreView = new TextView(this);
        scoreView.setTextColor(Color.rgb(180,200,220)); scoreView.setGravity(Gravity.CENTER);
        root.addView(scoreView);

        word = new TextView(this);
        word.setTextColor(Color.rgb(120, 220, 170)); word.setTextSize(44); word.setTypeface(Typeface.DEFAULT_BOLD);
        word.setGravity(Gravity.CENTER); word.setPadding(0, UiTheme.dp(this,24), 0, UiTheme.dp(this,24));
        root.addView(word);

        for (int i = 0; i < 4; i++) {
            opts[i] = new Button(this);
            opts[i].setTextSize(18); opts[i].setBackgroundColor(Color.rgb(28, 42, 58)); opts[i].setTextColor(Color.WHITE);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, UiTheme.dp(this,6), 0, 0); opts[i].setLayoutParams(lp);
            final int bi = i;
            opts[i].setOnClickListener(v -> answer(bi));
            root.addView(opts[i]);
        }

        feedback = new TextView(this);
        feedback.setGravity(Gravity.CENTER); feedback.setTextSize(18);
        feedback.setPadding(0, UiTheme.dp(this,12), 0, 0);
        root.addView(feedback);

        setContentView(root);
        showQuestion();
    }

    private String correct;
    private void showQuestion() {
        feedback.setText("");
        if (qIndex >= order.size()) {
            word.setText("انتهت اللعبة");
            feedback.setText("نتيجتك: " + score + " من " + order.size());
            for (Button o : opts) o.setVisibility(View.GONE);
            scoreView.setText("");
            return;
        }
        String[] q = bank[order.get(qIndex)];
        word.setText(q[0]);
        correct = q[1];
        scoreView.setText("السؤال " + (qIndex + 1) + " من " + order.size() + " — النقاط: " + score);

        List<String> choices = new ArrayList<>();
        choices.add(correct);
        List<String> distract = new ArrayList<>();
        for (String s : pool) if (!s.equals(correct)) distract.add(s);
        Collections.shuffle(distract);
        choices.add(distract.get(0)); choices.add(distract.get(1)); choices.add(distract.get(2));
        Collections.shuffle(choices);
        for (int i = 0; i < 4; i++) { opts[i].setText(choices.get(i)); opts[i].setEnabled(true); }
    }

    private void answer(int i) {
        boolean ok = opts[i].getText().toString().equals(correct);
        if (ok) { score++; feedback.setText("✓ أحسنت"); feedback.setTextColor(Color.rgb(120,220,170)); UiSound.confirm(this); }
        else { feedback.setText("✗ الصواب: " + correct); feedback.setTextColor(Color.rgb(235,120,90)); }
        for (Button o : opts) o.setEnabled(false);
        word.postDelayed(() -> { qIndex++; showQuestion(); }, 900);
    }
}
