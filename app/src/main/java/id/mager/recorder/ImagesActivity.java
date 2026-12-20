package id.mager.recorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Kelola gambar acuan ala jendela IF IMAGE di Macro Recorder:
 * thumbnail, ambil (capture) langsung dari layar, uji, sisipkan, hapus.
 */
public class ImagesActivity extends Activity {

    public static final String EXTRA_INSERT = "insert";
    private static final String EXTRA_TEST_RESULT = "test_result";
    private static final int REQ_CAPTURE = 21;

    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout list;
    private String pendingAction;   // "new", "retake:<nama>", "test:<nama>"

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView btn(String t, android.view.View.OnClickListener l) {
        TextView b = Ui.chip(this, t, l);
        b.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(42)));
        Ui.gap(b, 0, 8);
        return b;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Gambar (IF IMAGE)");
        getWindow().setStatusBarColor(Ui.PRIMARY);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(24));
        sv.addView(root);

        TextView info = new TextView(this);
        info.setText("📷 Ambil Gambar: aplikasi pindah ke game, hitung mundur 3 detik, "
                + "lalu layar dipotret. Tandai area tombolnya dan beri nama.\n"
                + "🧪 Uji: cek apakah gambar ketemu di layar game sekarang.");
        info.setTextColor(0xFF455A64);
        info.setTextSize(13);
        root.addView(info);

        TextView add = Ui.button(this, "📷  Ambil Gambar Baru", Ui.PRIMARY, 0xFFFFFFFF, v -> startCapture("new"));
        add.setTextSize(16);
        root.addView(add, Ui.fullWidth(this, 12));

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        setContentView(sv);
        handleTestResult(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleTestResult(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void handleTestResult(Intent it) {
        if (it == null) return;
        String r = it.getStringExtra(EXTRA_TEST_RESULT);
        if (r == null) return;
        it.removeExtra(EXTRA_TEST_RESULT);
        new AlertDialog.Builder(this).setTitle("Hasil Uji").setMessage(r)
                .setPositiveButton("OK", null).show();
    }

    private void refresh() {
        list.removeAllViews();
        List<String> names = Scripts.listImages(this);
        if (names.isEmpty()) {
            TextView e = new TextView(this);
            e.setText("Belum ada gambar.");
            e.setPadding(0, dp(16), 0, 0);
            list.addView(e);
            return;
        }
        for (final String n : names) {
            Bitmap b = Scripts.loadImage(this, n);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(10), dp(12), dp(6));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.WHITE);
            bg.setCornerRadius(dp(18));
            card.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(10);
            list.addView(card, lp);

            LinearLayout top = new LinearLayout(this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            ImageView iv = new ImageView(this);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(ImageView.ScaleType.FIT_START);
            GradientDrawable ibg = new GradientDrawable();
            ibg.setColor(0xFFE0E0E0);
            ibg.setStroke(dp(1), 0xFFB0BEC5);
            iv.setBackground(ibg);
            iv.setPadding(dp(2), dp(2), dp(2), dp(2));
            if (b != null) iv.setImageBitmap(b);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(120), dp(56));
            top.addView(iv, ilp);

            TextView t = new TextView(this);
            t.setText(n + (b != null ? "\n" + b.getWidth() + "×" + b.getHeight() + " px" : "\n(rusak)"));
            t.setTextColor(0xFF263238);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setPadding(dp(12), 0, 0, 0);
            top.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(top);

            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setPadding(0, dp(10), 0, dp(4));
            LinearLayout row = new LinearLayout(this);
            hs.addView(row);
            row.addView(btn("📷 Ambil Ulang", v -> startCapture("retake:" + n)));
            row.addView(btn("🧪 Uji", v -> startCapture("test:" + n)));
            row.addView(btn("➕ Sisipkan", v -> {
                Intent r = new Intent();
                r.putExtra(EXTRA_INSERT, "IF IMAGE : " + n + " : 92");
                setResult(RESULT_OK, r);
                finish();
            }));
            row.addView(btn("🗑", v -> new AlertDialog.Builder(this)
                    .setTitle("Hapus gambar \"" + n + "\"?")
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Hapus", (d, w) -> {
                        Scripts.deleteImage(this, n);
                        refresh();
                    }).show()));
            card.addView(hs);
        }
    }

    // ---------- ambil / uji dari layar ----------
    private void startCapture(String action) {
        pendingAction = action;
        if (CaptureService.instance == null) {
            toast("Izinkan rekam layar dulu");
            try {
                MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
                startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE);
            } catch (Exception e) {
                toast("Perangkat tidak mendukung rekam layar");
            }
            return;
        }
        countdownAndGrab();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CAPTURE) return;
        if (resultCode != RESULT_OK || data == null) {
            toast("Izin rekam layar ditolak");
            return;
        }
        Intent s = new Intent(this, CaptureService.class);
        s.putExtra(CaptureService.EXTRA_CODE, resultCode);
        s.putExtra(CaptureService.EXTRA_DATA, data);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(s);
        else startService(s);
        h.postDelayed(this::countdownAndGrab, 800);
    }

    private void countdownAndGrab() {
        final String action = pendingAction;
        if (action == null) return;
        final MacroService ms = MacroService.instance;
        moveTaskToBack(true);
        Toast.makeText(getApplicationContext(), "Buka layar game… 3", Toast.LENGTH_SHORT).show();
        h.postDelayed(() -> Toast.makeText(getApplicationContext(), "2", Toast.LENGTH_SHORT).show(), 1000);
        h.postDelayed(() -> Toast.makeText(getApplicationContext(), "1", Toast.LENGTH_SHORT).show(), 2000);
        h.postDelayed(() -> {
            if (ms != null) ms.setPanelVisible(false);
            h.postDelayed(() -> new Thread(() -> doGrab(action, ms)).start(), 400);
        }, 3000);
    }

    private void doGrab(String action, MacroService ms) {
        CaptureService cs = CaptureService.instance;
        Bitmap shot = cs != null ? cs.grab() : null;
        h.post(() -> { if (ms != null) ms.setPanelVisible(true); });
        if (shot == null) {
            h.post(() -> {
                toast("Gagal memotret layar, coba lagi");
                bringBack(null);
            });
            return;
        }
        if (action.startsWith("test:")) {
            String name = action.substring(5);
            Bitmap tpl = Scripts.loadImage(this, name);
            String msg;
            if (tpl == null) {
                msg = "Gambar \"" + name + "\" tidak ditemukan.";
            } else {
                int[] r = ImageMatcher.best(shot, tpl);
                if (r == null) {
                    msg = "Gambar \"" + name + "\" lebih besar dari layar.";
                } else {
                    double pct = r[2] / 10.0;
                    msg = (pct >= 92 ? "✅ KETEMU" : (pct >= 85 ? "⚠️ HAMPIR (turunkan mirip ke 85)" : "❌ TIDAK KETEMU"))
                            + "\n\nGambar: " + name
                            + "\nKemiripan terbaik: " + pct + "%"
                            + "\nPosisi tengah: " + r[0] + ", " + r[1]
                            + "\nUkuran layar: " + shot.getWidth() + "×" + shot.getHeight()
                            + "\n\n(Script memakai batas 92%. Di atas itu = dianggap ketemu.)";
                }
            }
            shot.recycle();
            final String fm = msg;
            h.post(() -> bringBack(fm));
            return;
        }
        boolean ok = Scripts.savePng(Scripts.shotFile(this), shot);
        shot.recycle();
        final String preset = action.startsWith("retake:") ? action.substring(7) : "";
        h.post(() -> {
            if (!ok) {
                toast("Gagal menyimpan tangkapan layar");
                bringBack(null);
                return;
            }
            Intent i = new Intent(this, CropActivity.class);
            i.putExtra(CropActivity.EXTRA_NAME, preset);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            startActivity(i);
        });
    }

    private void bringBack(String testResult) {
        Intent i = new Intent(this, ImagesActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        if (testResult != null) i.putExtra(EXTRA_TEST_RESULT, testResult);
        startActivity(i);
    }
}
