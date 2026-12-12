package id.mager.recorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Pilih area dari tangkapan layar untuk dijadikan gambar acuan IF IMAGE. */
public class CropActivity extends Activity {

    public static final String EXTRA_NAME = "name";

    private Bitmap shot;
    private CropView crop;
    private TextView info;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        shot = BitmapFactory.decodeFile(Scripts.shotFile(this).getAbsolutePath());
        if (shot == null) {
            Toast.makeText(this, "Tangkapan layar tidak ditemukan", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        setTitle("Ambil Gambar");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        info = new TextView(this);
        info.setTextColor(Color.WHITE);
        info.setPadding(24, 16, 24, 16);
        info.setText("Geser jari untuk menandai area gambar (kotak merah).");
        root.addView(info);

        crop = new CropView(this, shot);
        crop.listener = this::updateInfo;
        root.addView(crop, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout btns = new LinearLayout(this);
        btns.setGravity(Gravity.END);
        Button cancel = new Button(this);
        cancel.setText("Batal");
        cancel.setOnClickListener(v -> finish());
        Button save = new Button(this);
        save.setText("Simpan Gambar");
        save.setOnClickListener(v -> askName());
        btns.addView(cancel);
        btns.addView(save);
        root.addView(btns);

        setContentView(root);
    }

    private void updateInfo() {
        Rect r = crop.imageRect();
        if (r == null) return;
        info.setText("Area " + r.width() + "×" + r.height() + " px · titik tengah: "
                + r.centerX() + ", " + r.centerY() + "\n(bisa dipakai untuk TAP : "
                + r.centerX() + " : " + r.centerY() + ")");
    }

    private void askName() {
        final Rect r = crop.imageRect();
        if (r == null || r.width() < 6 || r.height() < 6) {
            Toast.makeText(this, "Tandai area dulu (minimal 6×6 px)", Toast.LENGTH_SHORT).show();
            return;
        }
        final EditText et = new EditText(this);
        et.setHint("contoh: tombol_ok");
        String preset = getIntent().getStringExtra(EXTRA_NAME);
        if (preset != null && !preset.isEmpty()) {
            et.setText(preset);
            et.setSelection(preset.length());
        }
        new AlertDialog.Builder(this)
                .setTitle("Nama gambar")
                .setView(et)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Simpan", (d, w) -> {
                    String name = Scripts.safe(et.getText().toString());
                    Bitmap part = Bitmap.createBitmap(shot, r.left, r.top, r.width(), r.height());
                    if (Scripts.saveImage(this, name, part)) {
                        Toast.makeText(this, "Tersimpan! Pakai di script:\nIF IMAGE : " + name + " : 92",
                                Toast.LENGTH_LONG).show();
                        finish();
                    } else {
                        Toast.makeText(this, "Gagal menyimpan", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    static class CropView extends View {
        final Bitmap bmp;
        final RectF dst = new RectF();
        final Paint stroke = new Paint();
        final Paint fill = new Paint();
        float scale = 1f;
        float sx, sy, ex, ey;
        boolean has;
        Runnable listener;

        CropView(Context c, Bitmap b) {
            super(c);
            bmp = b;
            stroke.setColor(0xFFFF1744);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(4f);
            fill.setColor(0x33FF1744);
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            scale = Math.min(w / (float) bmp.getWidth(), h / (float) bmp.getHeight());
            float dw = bmp.getWidth() * scale, dh = bmp.getHeight() * scale;
            dst.set((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawBitmap(bmp, null, dst, null);
            if (has) {
                RectF r = new RectF(Math.min(sx, ex), Math.min(sy, ey), Math.max(sx, ex), Math.max(sy, ey));
                canvas.drawRect(r, fill);
                canvas.drawRect(r, stroke);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = Math.max(dst.left, Math.min(dst.right, e.getX()));
            float y = Math.max(dst.top, Math.min(dst.bottom, e.getY()));
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    sx = ex = x;
                    sy = ey = y;
                    has = true;
                    break;
                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    ex = x;
                    ey = y;
                    if (listener != null) listener.run();
                    break;
                default:
                    break;
            }
            invalidate();
            return true;
        }

        /** Area terpilih dalam koordinat piksel layar asli. */
        Rect imageRect() {
            if (!has || scale <= 0) return null;
            int l = (int) ((Math.min(sx, ex) - dst.left) / scale);
            int t = (int) ((Math.min(sy, ey) - dst.top) / scale);
            int r = (int) ((Math.max(sx, ex) - dst.left) / scale);
            int b = (int) ((Math.max(sy, ey) - dst.top) / scale);
            l = Math.max(0, Math.min(bmp.getWidth() - 1, l));
            t = Math.max(0, Math.min(bmp.getHeight() - 1, t));
            r = Math.max(l + 1, Math.min(bmp.getWidth(), r));
            b = Math.max(t + 1, Math.min(bmp.getHeight(), b));
            return new Rect(l, t, r, b);
        }
    }
}
