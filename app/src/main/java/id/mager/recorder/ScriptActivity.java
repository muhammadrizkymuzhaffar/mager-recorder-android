package id.mager.recorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.List;

/** Editor & pemutar script ala Macro Recorder (.mcr). */
public class ScriptActivity extends Activity {

    private static final int REQ_CAPTURE = 11;
    private static final int REQ_IMPORT = 12;
    private static final int REQ_IMAGES = 13;

    private static final String EXAMPLE =
            "// Contoh script Mager Recorder\n"
            + "// 1. Tekan 📷 Izin Layar, lalu tampilkan panel melayang\n"
            + "// 2. Buka aplikasi/game, tekan 📷 di panel, tandai tombolnya,\n"
            + "//    beri nama misalnya: tombol_ok\n"
            + "// 3. Tekan ▶ Jalankan\n\n"
            + "LABEL : Ulang\n"
            + "IF IMAGE : tombol_ok : 92\n"
            + "  TAP IMAGE : tombol_ok : 92\n"
            + "  DELAY : 500\n"
            + "ENDIF\n"
            + "DELAY : 300\n"
            + "GOTO : Ulang\n";

    private static final String HELP =
            "PERINTAH (pisahkan dengan  : )\n\n"
            + "LABEL : nama — penanda\n"
            + "GOTO : nama — lompat ke LABEL\n"
            + "DELAY : ms — tunggu (1000 = 1 detik)\n"
            + "TAP : x : y [: lama_ms] — ketuk\n"
            + "SWIPE : x1 : y1 : x2 : y2 [: ms] — geser\n"
            + "HOLD : x : y [: ms] — tekan-tahan di satu titik (mis. joystick)\n"
            + "BACK / HOME / RECENTS — tombol sistem\n\n"
            + "IF IMAGE : gambar [: mirip%] — kalau gambar ada di layar\n"
            + "IF NOT IMAGE : gambar [: mirip%] — kalau TIDAK ada\n"
            + "ELSE — selain itu\n"
            + "ENDIF — akhir IF\n"
            + "TAP IMAGE : gambar [: mirip%] — ketuk tengah gambar\n"
            + "WAIT IMAGE : gambar [: mirip%] [: batas_ms] — tunggu gambar muncul\n"
            + "STOP — berhenti\n"
            + "// komentar — diabaikan\n\n"
            + "mirip% bawaan 92. Turunkan (mis. 85) kalau gambar tidak terdeteksi.\n"
            + "Ambil gambar: tombol 📷 di panel melayang.\n"
            + "Koordinat x,y: lihat saat menandai gambar (titik tengah).\n"
            + "Berhenti darurat: tombol Volume Bawah atau ⏹ di panel.";

    private final Handler h = new Handler(Looper.getMainLooper());
    private EditText nameEt;
    private EditText codeEt;
    private boolean runAfterCapture;

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private Button btn(String t, android.view.View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setOnClickListener(l);
        return b;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private LinearLayout scrollRow(LinearLayout root) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(row);
        root.addView(hs);
        return row;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Script");
        getWindow().setStatusBarColor(Ui.PRIMARY);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        // ---- atas: nama script + buka + baru ----
        LinearLayout top = Ui.row(this);
        top.setPadding(dp(12), dp(10), dp(12), dp(4));
        nameEt = new EditText(this);
        nameEt.setHint("nama script");
        nameEt.setSingleLine(true);
        nameEt.setTextSize(17);
        nameEt.setTextColor(Ui.TEXT);
        top.addView(nameEt, Ui.weight(1f));
        TextView open = Ui.button(this, "📂", Ui.CARD, Ui.TEXT, v -> openDialog());
        open.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        top.addView(open);
        Ui.gap(open, 8, 0);
        TextView neu = Ui.button(this, "＋", Ui.CARD, Ui.TEXT, v -> {
            nameEt.setText("script_baru");
            codeEt.setText(EXAMPLE);
        });
        neu.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        top.addView(neu);
        Ui.gap(neu, 8, 0);
        root.addView(top);

        // ---- chip sisip perintah ----
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout quick = Ui.row(this);
        quick.setPadding(dp(12), dp(4), dp(12), dp(6));
        hs.addView(quick);
        root.addView(hs);
        String[][] snippets = {
                {"IF IMAGE", "IF IMAGE : nama_gambar : 92"},
                {"TAP IMAGE", "TAP IMAGE : nama_gambar : 92"},
                {"ENDIF", "ENDIF"},
                {"DELAY", "DELAY : 500"},
                {"TAP", "TAP : 540 : 1200"},
                {"SWIPE", "SWIPE : 540 : 1600 : 540 : 600 : 300"},
                {"HOLD", "HOLD : 345 : 520 : 2000"},
                {"LABEL", "LABEL : Ulang"},
                {"GOTO", "GOTO : Ulang"},
                {"IF NOT", "IF NOT IMAGE : nama_gambar : 92"},
                {"ELSE", "ELSE"},
                {"WAIT IMAGE", "WAIT IMAGE : nama_gambar : 92 : 10000"},
                {"BACK", "BACK"},
                {"HOME", "HOME"},
                {"STOP", "STOP"},
        };
        for (final String[] sn : snippets) {
            TextView c = Ui.chip(this, sn[0], v -> insertLine(sn[1]));
            quick.addView(c);
            Ui.gap(c, 0, 8);
            c.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(40)));
            Ui.gap(c, 0, 8);
        }

        // ---- editor ----
        codeEt = new EditText(this);
        codeEt.setTypeface(Typeface.MONOSPACE);
        codeEt.setTextSize(13);
        codeEt.setTextColor(Ui.TEXT);
        codeEt.setGravity(Gravity.TOP | Gravity.START);
        codeEt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        codeEt.setHorizontallyScrolling(true);
        codeEt.setBackground(Ui.round(Ui.CARD, dp(16)));
        codeEt.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        elp.setMargins(dp(12), dp(2), dp(12), dp(10));
        root.addView(codeEt, elp);

        // ---- bar bawah (mudah dijangkau jempol) ----
        LinearLayout bottom = Ui.bottomBar(this);
        LinearLayout r1 = Ui.row(this);
        TextView save = Ui.button(this, "💾", Ui.GRAY_SOFT, Ui.TEXT, v -> {
            if (save()) toast("Tersimpan");
        });
        save.setContentDescription("Simpan");
        r1.addView(save, Ui.weight(1f));
        TextView stop = Ui.button(this, "⏹ Stop", Ui.RED_SOFT, Ui.RED, v -> {
            if (MacroService.instance != null) MacroService.instance.stopAll();
        });
        r1.addView(stop, Ui.weight(1.5f));
        Ui.gap(stop, 8, 0);
        TextView play = Ui.button(this, "▶  Jalankan", Ui.GREEN, 0xFFFFFFFF, v -> run());
        play.setTextSize(17);
        r1.addView(play, Ui.weight(2.5f));
        Ui.gap(play, 8, 0);
        bottom.addView(r1);

        LinearLayout r2 = Ui.row(this);
        TextView img = Ui.button(this, "🖼 Gambar", Ui.PRIMARY_SOFT, Ui.PRIMARY,
                v -> startActivityForResult(new Intent(this, ImagesActivity.class), REQ_IMAGES));
        r2.addView(img, Ui.weight(1f));
        TextView imp = Ui.button(this, "📥 Impor", Ui.PRIMARY_SOFT, Ui.PRIMARY, v -> pickMcr());
        r2.addView(imp, Ui.weight(1f));
        Ui.gap(imp, 8, 0);
        TextView more = Ui.button(this, "⋯ Lainnya", Ui.GRAY_SOFT, Ui.TEXT, v -> moreMenu());
        r2.addView(more, Ui.weight(1f));
        Ui.gap(more, 8, 0);
        LinearLayout.LayoutParams r2lp = Ui.fullWidth(this, 8);
        bottom.addView(r2, r2lp);
        root.addView(bottom, Ui.fullWidth(this, 0));

        setContentView(root);

        String last = getSharedPreferences("mager", MODE_PRIVATE).getString("lastScript", null);
        String text = last != null ? Scripts.readScript(this, last) : null;
        if (text != null) {
            nameEt.setText(last);
            codeEt.setText(text);
        } else {
            nameEt.setText("contoh");
            codeEt.setText(EXAMPLE);
        }
    }

    private void moreMenu() {
        final String[] items = {"📷  Izin rekam layar", "🫧  Tampilkan panel melayang", "❔  Bantuan perintah", "🗑  Hapus script ini"};
        new AlertDialog.Builder(this)
                .setTitle("Lainnya")
                .setItems(items, (d, i) -> {
                    if (i == 0) requestCapture();
                    else if (i == 1) {
                        if (MacroService.instance == null) {
                            toast("Aktifkan layanan aksesibilitas dulu");
                            return;
                        }
                        MacroService.instance.showPanel();
                        moveTaskToBack(true);
                    } else if (i == 2) {
                        new AlertDialog.Builder(this).setTitle("Bantuan Script").setMessage(HELP)
                                .setPositiveButton("OK", null).show();
                    } else deleteCurrent();
                })
                .show();
    }

    private void insertLine(String line) {
        int pos = Math.max(0, codeEt.getSelectionStart());
        String txt = codeEt.getText().toString();
        String ins = (pos > 0 && txt.charAt(pos - 1) != '\n' ? "\n" : "") + line + "\n";
        codeEt.getText().insert(pos, ins);
    }

    private String currentName() {
        return Scripts.safe(nameEt.getText().toString());
    }

    private boolean save() {
        String n = currentName();
        nameEt.setText(n);
        boolean ok = Scripts.writeScript(this, n, codeEt.getText().toString());
        if (ok) getSharedPreferences("mager", MODE_PRIVATE).edit().putString("lastScript", n).apply();
        else toast("Gagal menyimpan");
        return ok;
    }

    private void openDialog() {
        final List<String> names = Scripts.listScripts(this);
        if (names.isEmpty()) {
            toast("Belum ada script tersimpan");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Buka script")
                .setItems(names.toArray(new String[0]), (d, i) -> {
                    String n = names.get(i);
                    String t = Scripts.readScript(this, n);
                    if (t != null) {
                        nameEt.setText(n);
                        codeEt.setText(t);
                        getSharedPreferences("mager", MODE_PRIVATE).edit().putString("lastScript", n).apply();
                    }
                })
                .show();
    }

    private void deleteCurrent() {
        final String n = currentName();
        new AlertDialog.Builder(this)
                .setTitle("Hapus script \"" + n + "\"?")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Hapus", (d, w) -> {
                    Scripts.deleteScript(this, n);
                    nameEt.setText("contoh");
                    codeEt.setText(EXAMPLE);
                    toast("Dihapus");
                })
                .show();
    }

    private void imagesDialog() {
        final List<String> names = Scripts.listImages(this);
        if (names.isEmpty()) {
            toast("Belum ada gambar. Ambil pakai 📷 di panel melayang.");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Gambar tersimpan (ketuk untuk menyisipkan)")
                .setItems(names.toArray(new String[0]), (d, i) ->
                        insertLine("IF IMAGE : " + names.get(i) + " : 92"))
                .setNeutralButton("Tutup", null)
                .show();
    }

    private void requestCapture() {
        try {
            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE);
        } catch (Exception e) {
            toast("Perangkat tidak mendukung rekam layar");
        }
    }

    private void pickMcr() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, REQ_IMPORT);
        } catch (Exception e) {
            toast("Tidak ada pengelola file");
        }
    }

    private void run() {
        if (!save()) return;
        if (MacroService.instance == null) {
            toast("Aktifkan layanan aksesibilitas Mager Recorder dulu");
            return;
        }
        String code = codeEt.getText().toString();
        try {
            ScriptEngine.parse(code);
        } catch (Exception e) {
            new AlertDialog.Builder(this).setTitle("Script error")
                    .setMessage(e.getMessage()).setPositiveButton("OK", null).show();
            return;
        }
        if (ScriptEngine.needsImages(code) && CaptureService.instance == null) {
            runAfterCapture = true;
            toast("Script butuh deteksi gambar — izinkan rekam layar");
            requestCapture();
            return;
        }
        runNow();
    }

    private void runNow() {
        MacroService s = MacroService.instance;
        if (s == null) return;
        s.runScript(codeEt.getText().toString(), 1200);
        moveTaskToBack(true);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_CAPTURE) {
            if (resultCode != RESULT_OK || data == null) {
                runAfterCapture = false;
                toast("Izin rekam layar ditolak");
                return;
            }
            Intent s = new Intent(this, CaptureService.class);
            s.putExtra(CaptureService.EXTRA_CODE, resultCode);
            s.putExtra(CaptureService.EXTRA_DATA, data);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(s);
            else startService(s);
            toast("Deteksi gambar aktif ✓");
            if (runAfterCapture) {
                runAfterCapture = false;
                h.postDelayed(this::runNow, 900);
            }
        } else if (requestCode == REQ_IMAGES && resultCode == RESULT_OK && data != null) {
            String line = data.getStringExtra(ImagesActivity.EXTRA_INSERT);
            if (line != null) insertLine(line);
        } else if (requestCode == REQ_IMPORT && resultCode == RESULT_OK && data != null && data.getData() != null) {
            importMcr(data.getData());
        }
    }

    private void importMcr(Uri uri) {
        String display = "impor";
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) display = c.getString(idx);
            }
        } catch (Exception ignored) { }
        String base = display.replaceAll("\\.[^.]*$", "");
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IllegalStateException("file kosong");
            String text = Scripts.decodeText(Scripts.readAll(in));
            boolean bundle = McrImporter.isBundle(text);
            String converted = McrImporter.convert(this, text, base);
            nameEt.setText(Scripts.safe(base));
            codeEt.setText(converted);
            save();
            new AlertDialog.Builder(this)
                    .setTitle("Impor berhasil")
                    .setMessage(bundle
                            ? "Script \"" + Scripts.safe(base) + "\" dan gambarnya sudah siap.\nTekan ▶ Jalankan."
                            : "Script \"" + Scripts.safe(base) + "\" sudah dikonversi dan gambarnya disimpan.\n\n"
                            + "Ingat: gambar & koordinat dari .mcr berasal dari layar PC, "
                            + "jadi biasanya perlu diganti dengan gambar dari layar HP (📷) "
                            + "dan koordinat TAP disesuaikan.")
                    .setPositiveButton("OK", null)
                    .show();
        } catch (Exception e) {
            toast("Gagal impor: " + e.getMessage());
        }
    }
}
