package id.mager.recorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.function.LongConsumer;

/** Edit makro: ganti nama, ubah jeda tiap langkah, hapus langkah. */
public class EditActivity extends Activity {

    private List<MacroStore.Macro> all;
    private MacroStore.Macro macro;
    private LinearLayout stepsBox;
    private EditText nameEt;

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private Button button(String t) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        return b;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        long id = getIntent().getLongExtra("id", -1);
        all = MacroStore.load(this);
        macro = MacroStore.find(all, id);
        if (macro == null) {
            finish();
            return;
        }

        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(24));
        sv.addView(root);

        TextView lbl = new TextView(this);
        lbl.setText("Nama makro");
        root.addView(lbl);
        nameEt = new EditText(this);
        nameEt.setText(macro.name);
        root.addView(nameEt);

        Button allDelay = button("⏱ Samakan semua jeda…");
        allDelay.setOnClickListener(v -> askNumber("Jeda semua langkah (ms)", 500, val -> {
            for (MacroStore.Step s : macro.steps) s.delay = val;
            render();
        }));
        root.addView(allDelay);

        stepsBox = new LinearLayout(this);
        stepsBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(stepsBox);

        Button save = button("💾 Simpan");
        save.setOnClickListener(v -> {
            String n = nameEt.getText().toString().trim();
            if (!n.isEmpty()) macro.name = n;
            MacroStore.save(this, all);
            Toast.makeText(this, "Tersimpan", Toast.LENGTH_SHORT).show();
            finish();
        });
        root.addView(save);

        setContentView(sv);
        render();
    }

    private void render() {
        stepsBox.removeAllViews();
        if (macro.steps.isEmpty()) {
            TextView e = new TextView(this);
            e.setText("Tidak ada langkah.");
            e.setPadding(0, dp(12), 0, dp(12));
            stepsBox.addView(e);
        }
        for (int i = 0; i < macro.steps.size(); i++) {
            final MacroStore.Step s = macro.steps.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(6), 0, dp(6));

            TextView t = new TextView(this);
            t.setText("#" + (i + 1) + "  " + s.describe()
                    + "\njeda " + s.delay + " ms · durasi " + s.duration + " ms");
            t.setTextSize(13);
            row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            Button delay = button("⏱");
            delay.setOnClickListener(v -> askNumber("Jeda sebelum langkah (ms)", s.delay, val -> {
                s.delay = val;
                render();
            }));
            row.addView(delay);

            Button del = button("✕");
            del.setOnClickListener(v -> {
                macro.steps.remove(s);
                render();
            });
            row.addView(del);
            stepsBox.addView(row);
        }
    }

    private void askNumber(String title, long initial, LongConsumer cb) {
        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setText(String.valueOf(initial));
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(et)
                .setNegativeButton("Batal", null)
                .setPositiveButton("OK", (d, w) -> {
                    try {
                        cb.accept(Math.max(0, Long.parseLong(et.getText().toString().trim())));
                    } catch (NumberFormatException ignored) { }
                })
                .show();
    }
}
