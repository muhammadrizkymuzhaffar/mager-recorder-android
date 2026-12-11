package id.mager.recorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class MainActivity extends Activity {

    private static final float[] SPEEDS = {0.5f, 1f, 1.5f, 2f, 4f, 10f};
    private static final String[] SPEED_LABELS = {"0,5x (lambat)", "1x (normal)", "1,5x", "2x", "4x", "10x (ngebut)"};

    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout listBox;
    private TextView svcStatus;

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private LinearLayout card(LinearLayout parent, String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFFFFFFF);
        bg.setCornerRadius(dp(14));
        c.setBackground(bg);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        parent.addView(c, lp);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(16);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(0xFF263238);
        t.setPadding(0, 0, 0, dp(8));
        c.addView(t);
        return c;
    }

    private Button button(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        return b;
    }

    private TextView text(String s, int sizeSp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        return t;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFFF1F4F7);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(24));
        sv.addView(root);

        TextView title = text("😴 Mager Recorder", 26, 0xFF263238);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);
        TextView sub = text("Rekam ketukan & geseran sekali, putar ulang sepuasnya.", 14, 0xFF607D8B);
        sub.setPadding(0, dp(2), 0, dp(14));
        root.addView(sub);

        // 1. Layanan
        LinearLayout c1 = card(root, "1. Izin Layanan");
        svcStatus = text("", 14, 0xFF37474F);
        c1.addView(svcStatus);
        Button svcBtn = button("Buka Pengaturan Aksesibilitas");
        svcBtn.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                toast("Cari \"Mager Recorder\" lalu aktifkan");
            } catch (Exception e) {
                toast("Buka Setelan > Aksesibilitas secara manual");
            }
        });
        c1.addView(svcBtn);

        // 2. Kontrol
        LinearLayout c2 = card(root, "2. Kontrol");
        Button recBtn = button("⏺  Mulai Rekam");
        recBtn.setOnClickListener(v -> {
            MacroService s = MacroService.instance;
            if (s == null) { toast("Aktifkan layanan dulu (langkah 1)"); return; }
            s.showPanel();
            moveTaskToBack(true);
            h.postDelayed(() -> { if (MacroService.instance != null) MacroService.instance.startRecording(); }, 800);
        });
        c2.addView(recBtn);
        Button panelBtn = button("🪟  Tampilkan Panel Melayang");
        panelBtn.setOnClickListener(v -> {
            MacroService s = MacroService.instance;
            if (s == null) { toast("Aktifkan layanan dulu (langkah 1)"); return; }
            s.showPanel();
            moveTaskToBack(true);
        });
        c2.addView(panelBtn);
        Button scriptBtn = button("📜  Script & Deteksi Gambar (ala .mcr)");
        scriptBtn.setOnClickListener(v -> startActivity(new Intent(this, ScriptActivity.class)));
        c2.addView(scriptBtn);

        // 3. Pengaturan putar
        LinearLayout c3 = card(root, "3. Pengaturan Putar");
        c3.addView(text("Ulangi berapa kali? (0 = tanpa batas)", 13, 0xFF607D8B));
        EditText loops = new EditText(this);
        loops.setInputType(InputType.TYPE_CLASS_NUMBER);
        loops.setText(String.valueOf(MacroStore.getLoops(this)));
        loops.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                try {
                    MacroStore.setLoops(MainActivity.this, Integer.parseInt(e.toString().trim()));
                } catch (NumberFormatException ignored) { }
            }
        });
        c3.addView(loops);
        c3.addView(text("Kecepatan putar", 13, 0xFF607D8B));
        Spinner speed = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, SPEED_LABELS);
        speed.setAdapter(ad);
        float cur = MacroStore.getSpeed(this);
        for (int i = 0; i < SPEEDS.length; i++) if (Math.abs(SPEEDS[i] - cur) < 0.01f) speed.setSelection(i);
        speed.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                MacroStore.setSpeed(MainActivity.this, SPEEDS[pos]);
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        c3.addView(speed);

        // 4. Daftar makro
        LinearLayout c4 = card(root, "4. Daftar Makro");
        c4.addView(text("Ketuk nama makro untuk memilihnya (dipakai tombol ▶ di panel).", 12, 0xFF90A4AE));
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        c4.addView(listBox);

        // 5. Cara pakai
        LinearLayout c5 = card(root, "Cara Pakai");
        c5.addView(text(
                "• ☰ geser panel  • ⏺ rekam  • ⏹ stop  • ▶ putar makro terpilih\n"
                + "• ◀ / ⌂ tombol Kembali / Home (ikut terekam saat merekam)\n"
                + "• 📷 ambil gambar layar untuk IF IMAGE (menu Script)\n"
                + "• ✕ tutup panel\n"
                + "• Tombol VOLUME BAWAH = berhenti darurat saat merekam/memutar\n"
                + "• Saat merekam layar sedikit kemerahan; ketukanmu tetap diteruskan ke aplikasi.\n"
                + "• Taruh panel di pojok yang tidak ikut diketuk makro.",
                13, 0xFF455A64));

        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        boolean on = MacroService.instance != null;
        svcStatus.setText(on ? "✅ Layanan aktif — siap dipakai" : "⚠️ Layanan belum aktif");
        svcStatus.setTextColor(on ? 0xFF2E7D32 : 0xFFC62828);

        listBox.removeAllViews();
        final List<MacroStore.Macro> all = MacroStore.load(this);
        if (all.isEmpty()) {
            TextView e = text("Belum ada makro. Tekan \"Mulai Rekam\".", 14, 0xFF90A4AE);
            e.setPadding(0, dp(10), 0, dp(4));
            listBox.addView(e);
            return;
        }
        MacroStore.Macro selected = MacroStore.getSelectedMacro(this);
        long selId = selected != null ? selected.id : -1;
        for (int i = all.size() - 1; i >= 0; i--) {
            final MacroStore.Macro m = all.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(6));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(10));
            bg.setColor(m.id == selId ? 0xFFE3F2FD : 0xFFF7F9FA);
            bg.setStroke(dp(1), m.id == selId ? 0xFF42A5F5 : 0xFFE0E0E0);
            row.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8);
            listBox.addView(row, lp);

            TextView name = text((m.id == selId ? "✔ " : "") + m.name, 15, 0xFF263238);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(name);
            row.addView(text(m.steps.size() + " langkah · " + MacroStore.formatMs(m.totalMs()), 12, 0xFF78909C));

            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            btns.setGravity(Gravity.END);
            Button play = button("▶ Putar");
            Button edit = button("✎ Edit");
            Button del = button("🗑 Hapus");
            btns.addView(play);
            btns.addView(edit);
            btns.addView(del);
            row.addView(btns);

            row.setOnClickListener(v -> {
                MacroStore.setSelected(this, m.id);
                refresh();
            });
            play.setOnClickListener(v -> {
                MacroStore.setSelected(this, m.id);
                MacroService s = MacroService.instance;
                if (s == null) { toast("Aktifkan layanan dulu (langkah 1)"); return; }
                s.showPanel();
                s.playSelected(1200);
                moveTaskToBack(true);
            });
            edit.setOnClickListener(v -> {
                Intent it = new Intent(this, EditActivity.class);
                it.putExtra("id", m.id);
                startActivity(it);
            });
            del.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle("Hapus makro?")
                    .setMessage(m.name)
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Hapus", (d, w) -> {
                        List<MacroStore.Macro> list = MacroStore.load(this);
                        MacroStore.Macro target = MacroStore.find(list, m.id);
                        if (target != null) list.remove(target);
                        MacroStore.save(this, list);
                        refresh();
                    })
                    .show());
        }
    }
}
