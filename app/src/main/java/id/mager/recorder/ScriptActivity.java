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
        setTitle("Script (ala .mcr)");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(10), dp(8), dp(10), dp(8));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        nameEt = new EditText(this);
        nameEt.setHint("nama script");
        nameEt.setSingleLine(true);
        top.addView(nameEt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(btn("📂 Buka", v -> openDialog()));
        top.addView(btn("＋ Baru", v -> {
            nameEt.setText("script_baru");
            codeEt.setText(EXAMPLE);
        }));
        root.addView(top);

        LinearLayout quick = scrollRow(root);
        String[][] snippets = {
                {"TAP", "TAP : 540 : 1200"},
                {"SWIPE", "SWIPE : 540 : 1600 : 540 : 600 : 300"},
                {"DELAY", "DELAY : 500"},
                {"IF IMAGE", "IF IMAGE : nama_gambar : 92"},
                {"IF NOT", "IF NOT IMAGE : nama_gambar : 92"},
                {"ELSE", "ELSE"},
                {"ENDIF", "ENDIF"},
                {"TAP IMAGE", "TAP IMAGE : nama_gambar : 92"},
                {"WAIT IMAGE", "WAIT IMAGE : nama_gambar : 92 : 10000"},
                {"LABEL", "LABEL : Ulang"},
                {"GOTO", "GOTO : Ulang"},
                {"BACK", "BACK"},
                {"HOME", "HOME"},
                {"STOP", "STOP"},
        };
        for (final String[] sn : snippets) quick.addView(btn(sn[0], v -> insertLine(sn[1])));

        codeEt = new EditText(this);
        codeEt.setTypeface(Typeface.MONOSPACE);
        codeEt.setTextSize(13);
        codeEt.setGravity(Gravity.TOP | Gravity.START);
        codeEt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        codeEt.setHorizontallyScrolling(true);
        root.addView(codeEt, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout act = scrollRow(root);
        act.addView(btn("💾 Simpan", v -> {
            if (save()) toast("Tersimpan");
        }));
        act.addView(btn("▶ Jalankan", v -> run()));
        act.addView(btn("⏹ Stop", v -> {
            if (MacroService.instance != null) MacroService.instance.stopAll();
        }));
        act.addView(btn("🪟 Panel", v -> {
            if (MacroService.instance == null) {
                toast("Aktifkan layanan aksesibilitas dulu");
                return;
            }
            MacroService.instance.showPanel();
            moveTaskToBack(true);
        }));

        LinearLayout more = scrollRow(root);
        more.addView(btn("📷 Izin Layar", v -> requestCapture()));
        more.addView(btn("📥 Impor .mcr", v -> pickMcr()));
        more.addView(btn("🖼 Gambar", v -> startActivityForResult(new Intent(this, ImagesActivity.class), REQ_IMAGES)));
        more.addView(btn("❔ Bantuan", v -> new AlertDialog.Builder(this)
                .setTitle("Bantuan Script").setMessage(HELP).setPositiveButton("OK", null).show()));
        more.addView(btn("🗑 Hapus", v -> deleteCurrent()));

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
