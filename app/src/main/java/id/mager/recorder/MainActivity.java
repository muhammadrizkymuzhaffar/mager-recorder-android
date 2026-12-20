package id.mager.recorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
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
    private LinearLayout statusCard;
    private TextView statusTitle, statusSub, statusBtn;

    private int dp(int v) { return Ui.dp(this, v); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private MacroService service() {
        MacroService s = MacroService.instance;
        if (s == null) toast("Aktifkan layanan Mager Recorder dulu (kotak paling atas)");
        return s;
    }

    /** Ubin menu besar: ikon + judul + keterangan. */
    private LinearLayout tile(String icon, String title, String sub, int bg, int fg, View.OnClickListener l) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(16), dp(16), dp(16), dp(16));
        t.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x22000000), Ui.round(bg, dp(18)), null));
        t.setClickable(true);
        t.setOnClickListener(l);
        t.setMinimumHeight(dp(110));
        t.addView(Ui.text(this, icon, 26, fg, false));
        TextView tt = Ui.text(this, title, 16, fg, true);
        tt.setPadding(0, dp(6), 0, 0);
        t.addView(tt);
        TextView ts = Ui.text(this, sub, 12, (fg & 0x00FFFFFF) | 0xAA000000, false);
        t.addView(ts);
        return t;
    }

    private TextView section(String s) {
        TextView t = Ui.text(this, s, 14, Ui.MUTED, true);
        t.setPadding(dp(4), dp(18), 0, dp(8));
        return t;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Ui.PRIMARY);
        if (getActionBar() != null) getActionBar().hide();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        ScrollView sv = new ScrollView(this);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), 0, dp(16), dp(16));
        sv.addView(c);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- header ----
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackground(Ui.round(Ui.PRIMARY, dp(24)));
        head.setPadding(dp(20), dp(22), dp(20), dp(22));
        head.addView(Ui.text(this, "😴 Mager Recorder", 26, 0xFFFFFFFF, true));
        TextView hs = Ui.text(this, "Rekam sekali, putar ulang sepuasnya.", 14, 0xDDFFFFFF, false);
        hs.setPadding(0, dp(4), 0, 0);
        head.addView(hs);
        LinearLayout hr = Ui.row(this);
        hr.setPadding(0, dp(12), 0, 0);
        TextView ver = Ui.text(this, "Versi " + Updater.localName(this), 12, 0xCCFFFFFF, false);
        hr.addView(ver, Ui.weight(1f));
        TextView upd = Ui.button(this, "🔄 Cek Update", 0x33FFFFFF, 0xFFFFFFFF, v -> Updater.check(this, false));
        upd.setTextSize(13);
        upd.setMinHeight(dp(40));
        hr.addView(upd);
        head.addView(hr);
        c.addView(head, Ui.fullWidth(this, 12));

        // ---- status layanan ----
        statusCard = Ui.card(this);
        LinearLayout sr = Ui.row(this);
        LinearLayout st = new LinearLayout(this);
        st.setOrientation(LinearLayout.VERTICAL);
        statusTitle = Ui.text(this, "", 16, Ui.TEXT, true);
        statusSub = Ui.text(this, "", 13, Ui.MUTED, false);
        st.addView(statusTitle);
        st.addView(statusSub);
        sr.addView(st, Ui.weight(1f));
        statusBtn = Ui.button(this, "Aktifkan", Ui.PRIMARY, 0xFFFFFFFF, v -> {
            try {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                toast("Cari \"Mager Recorder\" lalu aktifkan");
            } catch (Exception e) {
                toast("Buka Setelan > Aksesibilitas secara manual");
            }
        });
        statusBtn.setMinHeight(dp(44));
        sr.addView(statusBtn);
        statusCard.addView(sr);
        c.addView(statusCard, Ui.fullWidth(this, 12));

        // ---- menu utama (ubin besar) ----
        c.addView(section("MENU"));
        LinearLayout g1 = Ui.row(this);
        LinearLayout tScript = tile("📜", "Script", "Deteksi gambar (.mcr)", Ui.PRIMARY, 0xFFFFFFFF,
                v -> startActivity(new Intent(this, ScriptActivity.class)));
        g1.addView(tScript, Ui.weight(1f));
        LinearLayout tImg = tile("🖼", "Gambar", "Ambil & uji gambar", Ui.CARD, Ui.TEXT,
                v -> startActivity(new Intent(this, ImagesActivity.class)));
        g1.addView(tImg, Ui.weight(1f));
        Ui.gap(tImg, 10, 0);
        c.addView(g1);

        LinearLayout g2 = Ui.row(this);
        LinearLayout tRec = tile("⏺", "Rekam", "Rekam ketukan", Ui.CARD, Ui.TEXT, v -> {
            MacroService s = service();
            if (s == null) return;
            s.showPanel();
            moveTaskToBack(true);
            h.postDelayed(() -> { if (MacroService.instance != null) MacroService.instance.startRecording(); }, 800);
        });
        g2.addView(tRec, Ui.weight(1f));
        LinearLayout tPanel = tile("🫧", "Panel", "Bulatan melayang", Ui.CARD, Ui.TEXT, v -> {
            MacroService s = service();
            if (s == null) return;
            s.showPanel();
            moveTaskToBack(true);
        });
        g2.addView(tPanel, Ui.weight(1f));
        Ui.gap(tPanel, 10, 0);
        c.addView(g2, Ui.fullWidth(this, 10));

        // ---- pengaturan putar ----
        c.addView(section("PENGATURAN PUTAR MAKRO"));
        LinearLayout set = Ui.card(this);
        set.addView(Ui.text(this, "Ulangi berapa kali? (0 = tanpa batas)", 13, Ui.MUTED, false));
        EditText loops = new EditText(this);
        loops.setInputType(InputType.TYPE_CLASS_NUMBER);
        loops.setText(String.valueOf(MacroStore.getLoops(this)));
        loops.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int cc) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int cc) { }
            @Override public void afterTextChanged(Editable e) {
                try {
                    MacroStore.setLoops(MainActivity.this, Integer.parseInt(e.toString().trim()));
                } catch (NumberFormatException ignored) { }
            }
        });
        set.addView(loops);
        TextView spL = Ui.text(this, "Kecepatan putar", 13, Ui.MUTED, false);
        spL.setPadding(0, dp(8), 0, 0);
        set.addView(spL);
        Spinner speed = new Spinner(this);
        speed.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, SPEED_LABELS));
        float cur = MacroStore.getSpeed(this);
        for (int i = 0; i < SPEEDS.length; i++) if (Math.abs(SPEEDS[i] - cur) < 0.01f) speed.setSelection(i);
        speed.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                MacroStore.setSpeed(MainActivity.this, SPEEDS[pos]);
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        set.addView(speed);
        c.addView(set);

        // ---- daftar makro ----
        c.addView(section("MAKRO REKAMAN"));
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        c.addView(listBox);

        // ---- cara pakai ----
        c.addView(section("CARA PAKAI PANEL"));
        LinearLayout help = Ui.card(this);
        help.addView(Ui.text(this,
                "• Bulatan melayang: ketuk untuk buka/tutup tombol, geser untuk pindah (menempel ke tepi).\n"
                + "• Saat script/rekaman berjalan, bulatan berubah MERAH ■ — ketuk untuk BERHENTI.\n"
                + "• Tombol Volume Bawah juga menghentikan.\n"
                + "• Tombol di panel: ⏺ rekam · ▶ putar makro · 📷 ambil gambar · ◀ kembali · ⌂ home · ⏏ tutup panel.",
                13, Ui.TEXT, false));
        c.addView(help);

        // ---- bar bawah (jempol) ----
        LinearLayout bottom = Ui.bottomBar(this);
        LinearLayout br = Ui.row(this);
        TextView bRec = Ui.button(this, "⏺ Rekam", Ui.RED_SOFT, Ui.RED, v -> tRec.performClick());
        br.addView(bRec, Ui.weight(1f));
        TextView bScript = Ui.button(this, "📜  Buka Script", Ui.PRIMARY, 0xFFFFFFFF,
                v -> startActivity(new Intent(this, ScriptActivity.class)));
        bScript.setTextSize(16);
        br.addView(bScript, Ui.weight(1.6f));
        Ui.gap(bScript, 10, 0);
        bottom.addView(br);
        root.addView(bottom, Ui.fullWidth(this, 0));

        setContentView(root);
        if (savedInstanceState == null) Updater.check(this, true); // cek diam-diam saat dibuka
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        boolean on = MacroService.instance != null;
        statusTitle.setText(on ? "✅ Layanan aktif" : "⚠️ Layanan belum aktif");
        statusTitle.setTextColor(on ? Ui.GREEN : Ui.RED);
        statusSub.setText(on ? "Siap dipakai" : "Ketuk Aktifkan, lalu nyalakan Mager Recorder");
        statusBtn.setVisibility(on ? View.GONE : View.VISIBLE);
        statusCard.setBackground(Ui.round(on ? Ui.GREEN_SOFT : Ui.RED_SOFT, dp(18)));

        listBox.removeAllViews();
        final List<MacroStore.Macro> all = MacroStore.load(this);
        if (all.isEmpty()) {
            LinearLayout e = Ui.card(this);
            e.addView(Ui.text(this, "Belum ada makro. Tekan ⏺ Rekam.", 14, Ui.MUTED, false));
            listBox.addView(e);
            return;
        }
        MacroStore.Macro selected = MacroStore.getSelectedMacro(this);
        long selId = selected != null ? selected.id : -1;
        for (int i = all.size() - 1; i >= 0; i--) {
            final MacroStore.Macro m = all.get(i);
            boolean sel = m.id == selId;
            LinearLayout row = Ui.card(this);
            if (sel) row.setBackground(Ui.round(Ui.PRIMARY_SOFT, dp(18)));
            listBox.addView(row, Ui.fullWidth(this, 8));

            row.addView(Ui.text(this, (sel ? "✔ " : "") + m.name, 15, Ui.TEXT, true));
            row.addView(Ui.text(this, m.steps.size() + " langkah · " + MacroStore.formatMs(m.totalMs()), 12, Ui.MUTED, false));

            LinearLayout btns = Ui.row(this);
            btns.setGravity(Gravity.END);
            TextView play = Ui.button(this, "▶ Putar", Ui.GREEN, 0xFFFFFFFF, null);
            TextView edit = Ui.button(this, "✎", Ui.GRAY_SOFT, Ui.TEXT, null);
            TextView del = Ui.button(this, "🗑", Ui.GRAY_SOFT, Ui.TEXT, null);
            for (TextView b : new TextView[]{play, edit, del}) b.setMinHeight(dp(44));
            btns.addView(play, Ui.weight(2f));
            btns.addView(edit, Ui.weight(1f));
            Ui.gap(edit, 8, 0);
            btns.addView(del, Ui.weight(1f));
            Ui.gap(del, 8, 0);
            row.addView(btns, Ui.fullWidth(this, 10));

            row.setOnClickListener(v -> {
                MacroStore.setSelected(this, m.id);
                refresh();
            });
            play.setOnClickListener(v -> {
                MacroStore.setSelected(this, m.id);
                MacroService s = service();
                if (s == null) return;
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
