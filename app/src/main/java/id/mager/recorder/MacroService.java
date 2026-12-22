package id.mager.recorder;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Inti Mager Recorder: panel melayang, perekam sentuhan, dan pemutar ulang.
 * Rekam: lapisan transparan menangkap sentuhan, menyimpannya, lalu meneruskannya
 * ke aplikasi di bawahnya lewat dispatchGesture.
 */
public class MacroService extends AccessibilityService {

    public static MacroService instance;

    private WindowManager wm;
    private final Handler h = new Handler(Looper.getMainLooper());

    private LinearLayout panel;
    private WindowManager.LayoutParams panelLp;
    private TextView status;

    private RecordView recView;
    private WindowManager.LayoutParams recLp;

    private boolean recording;
    private boolean playing;
    private List<MacroStore.Step> recSteps;
    private long lastTime;

    private MacroStore.Macro playMacro;
    private int loopsTarget;
    private int loopsDone;
    private float speed = 1f;

    private volatile boolean scriptRunning;
    private Thread scriptThread;
    private final Map<String, int[]> tplCache = new HashMap<>();
    private final Map<String, int[]> tplSize = new HashMap<>();
    private int[] shotPx;
    private int shotW, shotH;
    private long shotAt;
    private static final long SHOT_MAX_AGE = 250;

    // ---------------- Siklus hidup ----------------
    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { stopPlayback(); }

    @Override
    public boolean onUnbind(Intent intent) {
        cleanup();
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        cleanup();
        instance = null;
        super.onDestroy();
    }

    /** Tombol Volume Bawah = berhenti darurat saat merekam / memutar. */
    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN && (playing || recording || scriptRunning)) {
            if (event.getAction() == KeyEvent.ACTION_UP) h.post(this::stopAll);
            return true;
        }
        return false;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private void setStatus(String s) {
        if (status != null) status.setText(s);
        updateBubble();
    }

    public boolean isRecording() { return recording; }
    public boolean isPlaying() { return playing; }

    // ---------------- Panel melayang (bulatan kecil + tombol lipat) ----------------
    private TextView bubble;
    private LinearLayout bar;
    private boolean expanded;

    private boolean busy() {
        return recording || playing || scriptRunning;
    }

    private GradientDrawable circle(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        g.setStroke(dp(2), 0x66FFFFFF);
        return g;
    }

    /** Ubah tampilan bulatan sesuai keadaan: diam / merekam / berjalan. */
    private void updateBubble() {
        if (bubble == null) return;
        if (recording) {
            bubble.setText("■");
            bubble.setBackground(circle(0xEEE53935));
        } else if (playing || scriptRunning) {
            bubble.setText("■");
            bubble.setBackground(circle(0xEEE53935));
        } else {
            bubble.setText(expanded ? "✕" : "Z");
            bubble.setBackground(circle(0xE6263238));
        }
        if (busy() && expanded) setExpanded(false);
    }

    private TextView barButton(String label, int color, String desc, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(17);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setContentDescription(desc);
        t.setOnClickListener(v -> {
            setExpanded(false);
            l.onClick(v);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
        t.setLayoutParams(lp);
        return t;
    }

    private int screenW() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    private boolean onRightSide() {
        return panelLp != null && panelLp.x + dp(22) > screenW() / 2;
    }

    private void setExpanded(boolean e) {
        if (panel == null || bar == null) return;
        expanded = e && !busy();
        bar.setVisibility(expanded ? View.VISIBLE : View.GONE);
        if (status != null) status.setVisibility(expanded ? View.VISIBLE : View.GONE);
        boolean right = onRightSide();
        panel.setLayoutDirection(right ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(expanded ? 0xE6263238 : 0x00000000);
        bg.setCornerRadius(dp(26));
        panel.setBackground(bg);
        panel.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        if (right) panelLp.x = Math.max(0, screenW() - panel.getMeasuredWidth() - dp(4));
        try { wm.updateViewLayout(panel, panelLp); } catch (Exception ignored) { }
        if (bubble != null && !busy()) bubble.setText(expanded ? "✕" : "Z");
    }

    /** Tempelkan bulatan ke tepi kiri/kanan terdekat. */
    private void snapToEdge() {
        if (panel == null) return;
        panel.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int w = panel.getMeasuredWidth();
        panelLp.x = (panelLp.x + w / 2 > screenW() / 2) ? Math.max(0, screenW() - w - dp(4)) : dp(4);
        try { wm.updateViewLayout(panel, panelLp); } catch (Exception ignored) { }
    }

    public void showPanel() {
        if (wm == null || panel != null) return;
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setPadding(dp(3), dp(3), dp(3), dp(3));

        bubble = new TextView(this);
        bubble.setTextColor(Color.WHITE);
        bubble.setTextSize(18);
        bubble.setTypeface(Typeface.DEFAULT_BOLD);
        bubble.setGravity(Gravity.CENTER);
        bubble.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        bubble.setContentDescription("Mager Recorder");
        bubble.setOnTouchListener(new View.OnTouchListener() {
            int startX, startY;
            float downX, downY;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = panelLp.x;
                        startY = panelLp.y;
                        downX = e.getRawX();
                        downY = e.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                        if (!moved && Math.hypot(dx, dy) > dp(8)) {
                            moved = true;
                            if (expanded) setExpanded(false);
                        }
                        if (moved) {
                            panelLp.x = startX + (int) dx;
                            panelLp.y = startY + (int) dy;
                            try { wm.updateViewLayout(panel, panelLp); } catch (Exception ignored) { }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            snapToEdge();
                        } else if (busy()) {
                            stopAll();          // ketuk saat berjalan = berhenti
                        } else {
                            setExpanded(!expanded);
                        }
                        return true;
                    default:
                        return true;
                }
            }
        });
        panel.addView(bubble);

        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(4), 0, dp(4), 0);
        bar.addView(barButton("⏺", 0xFFFF6E6E, "Rekam", v -> startRecording()));
        bar.addView(barButton("▶", 0xFF69F0AE, "Putar makro", v -> playSelected(300)));
        bar.addView(barButton("📷", 0xFFFFFFFF, "Ambil gambar", v -> captureTemplate()));
        bar.addView(barButton("◀", 0xFFFFFFFF, "Kembali", v -> global("back")));
        bar.addView(barButton("⌂", 0xFFFFFFFF, "Home", v -> global("home")));
        bar.addView(barButton("⏏", 0xFFB0BEC5, "Tutup panel", v -> hidePanel()));
        panel.addView(bar);

        status = new TextView(this);
        status.setTextColor(0xFFCFD8DC);
        status.setTextSize(11);
        status.setPadding(dp(2), 0, dp(10), 0);
        status.setText("Siap");
        panel.addView(status);

        panelLp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        panelLp.gravity = Gravity.TOP | Gravity.START;
        panelLp.x = dp(4);
        panelLp.y = dp(160);
        panelLp.alpha = 0.92f;
        expanded = false;
        bar.setVisibility(View.GONE);
        status.setVisibility(View.GONE);
        updateBubble();
        try {
            wm.addView(panel, panelLp);
        } catch (Exception e) {
            panel = null;
            bubble = null;
            bar = null;
            toast("Gagal menampilkan panel");
        }
    }

    public void setPanelVisible(boolean v) {
        if (panel != null) panel.setVisibility(v ? View.VISIBLE : View.INVISIBLE);
    }

    public void hidePanel() {
        stopAll();
        if (panel != null) {
            try { wm.removeView(panel); } catch (Exception ignored) { }
            panel = null;
            status = null;
            bubble = null;
            bar = null;
        }
    }

    private void bringPanelToFront() {
        if (panel == null) return;
        try {
            wm.removeView(panel);
            wm.addView(panel, panelLp);
        } catch (Exception ignored) { }
    }

    private void cleanup() {
        try { hidePanel(); } catch (Exception ignored) { }
    }

    public void stopAll() {
        if (recording) stopRecording();
        if (playing) stopPlayback();
        if (scriptRunning) stopScript();
    }

    // ---------------- Merekam ----------------
    public void startRecording() {
        if (recording || playing || scriptRunning || wm == null) return;
        showPanel();
        recSteps = new ArrayList<>();
        recView = new RecordView(this);
        recLp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        recLp.gravity = Gravity.TOP | Gravity.START;
        try {
            wm.addView(recView, recLp);
        } catch (Exception e) {
            recView = null;
            toast("Gagal mulai merekam");
            return;
        }
        bringPanelToFront();
        recording = true;
        lastTime = SystemClock.uptimeMillis();
        setStatus("● Rekam: 0");
        toast("Merekam… lakukan ketukan/geseran seperti biasa");
    }

    public void stopRecording() {
        if (!recording) return;
        recording = false;
        if (recView != null) {
            try { wm.removeView(recView); } catch (Exception ignored) { }
            recView = null;
        }
        if (recSteps == null || recSteps.isEmpty()) {
            setStatus("Kosong");
            toast("Tidak ada langkah yang terekam");
            return;
        }
        MacroStore.Macro m = new MacroStore.Macro();
        m.id = System.currentTimeMillis();
        m.name = "Makro " + new SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(new Date());
        m.steps = recSteps;
        List<MacroStore.Macro> all = MacroStore.load(this);
        all.add(m);
        MacroStore.save(this, all);
        MacroStore.setSelected(this, m.id);
        setStatus("Tersimpan ✓");
        toast("Tersimpan: " + m.name + " (" + m.steps.size() + " langkah)");
    }

    private void setRecTouchable(boolean touchable) {
        if (recView == null || recLp == null) return;
        if (touchable) recLp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else recLp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try { wm.updateViewLayout(recView, recLp); } catch (Exception ignored) { }
    }

    /** Teruskan sentuhan yang barusan direkam ke aplikasi di bawah lapisan rekam. */
    private void passThrough(MacroStore.Step s) {
        setRecTouchable(false);
        final Runnable restore = () -> { if (recording) setRecTouchable(true); };
        h.postDelayed(() -> {
            boolean ok = false;
            try {
                ok = dispatchGesture(buildGesture(s, 1f), new GestureResultCallback() {
                    @Override public void onCompleted(GestureDescription g) { h.postDelayed(restore, 40); }
                    @Override public void onCancelled(GestureDescription g) { h.postDelayed(restore, 40); }
                }, null);
            } catch (Exception ignored) { }
            if (!ok) restore.run();
        }, 60);
    }

    private void global(String type) {
        if (recording) {
            long now = SystemClock.uptimeMillis();
            MacroStore.Step s = new MacroStore.Step();
            s.type = type;
            s.delay = Math.max(0, now - lastTime);
            s.duration = 1;
            lastTime = now;
            recSteps.add(s);
            setStatus("● Rekam: " + recSteps.size());
        }
        performGlobalAction("home".equals(type) ? GLOBAL_ACTION_HOME : GLOBAL_ACTION_BACK);
    }

    private class RecordView extends View {
        private final List<float[]> pts = new ArrayList<>();   // {x, y, t(ms dari down)}
        private long downAt;
        private boolean down;
        private float curX, curY;
        private final Runnable sampler = new Runnable() {
            @Override public void run() {
                if (!down) return;
                long t = SystemClock.uptimeMillis() - downAt;
                float[] last = pts.isEmpty() ? null : pts.get(pts.size() - 1);
                // tambah titik berkala agar "tahan" di satu posisi ikut terekam
                if (last == null || t - last[2] >= 45) pts.add(new float[]{curX, curY, t});
                h.postDelayed(this, 50);
            }
        };

        RecordView(Context c) {
            super(c);
            setBackgroundColor(0x14FF1744);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = e.getRawX();
            float y = e.getRawY();
            curX = x;
            curY = y;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pts.clear();
                    downAt = SystemClock.uptimeMillis();
                    down = true;
                    pts.add(new float[]{x, y, 0});
                    h.postDelayed(sampler, 50);
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (!pts.isEmpty()) {
                        float[] last = pts.get(pts.size() - 1);
                        if (Math.hypot(x - last[0], y - last[1]) > dp(4))
                            pts.add(new float[]{x, y, (float) (SystemClock.uptimeMillis() - downAt)});
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    down = false;
                    h.removeCallbacks(sampler);
                    if (pts.isEmpty()) break;
                    long now = SystemClock.uptimeMillis();
                    pts.add(new float[]{x, y, (float) (now - downAt)});
                    MacroStore.Step s = new MacroStore.Step();
                    s.type = "gesture";
                    s.delay = Math.max(0, downAt - lastTime);
                    s.duration = Math.max(1, now - downAt);
                    int n = pts.size();
                    s.xs = new float[n];
                    s.ys = new float[n];
                    s.ts = new long[n];
                    for (int i = 0; i < n; i++) {
                        s.xs[i] = pts.get(i)[0];
                        s.ys[i] = pts.get(i)[1];
                        s.ts[i] = (long) pts.get(i)[2];
                    }
                    lastTime = now;
                    recSteps.add(s);
                    pts.clear();
                    setStatus("● Rekam: " + recSteps.size());
                    passThrough(s);
                    break;
                case MotionEvent.ACTION_CANCEL:
                    down = false;
                    h.removeCallbacks(sampler);
                    pts.clear();
                    break;
                default:
                    break;
            }
            return true;
        }
    }

    // ---------------- Memutar ulang ----------------
    private GestureDescription buildGesture(MacroStore.Step s, float spd) {
        Path p = new Path();
        p.moveTo(Math.max(0, s.xs[0]), Math.max(0, s.ys[0]));
        for (int i = 1; i < s.xs.length; i++) p.lineTo(Math.max(0, s.xs[i]), Math.max(0, s.ys[i]));
        long d = Math.max(1, (long) (s.duration / spd));
        d = Math.min(d, GestureDescription.getMaxGestureDuration());
        return new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, d))
                .build();
    }

    public void playSelected(long initialDelay) {
        MacroStore.Macro m = MacroStore.getSelectedMacro(this);
        if (m == null || m.steps.isEmpty()) {
            toast("Belum ada makro. Rekam dulu ya.");
            return;
        }
        play(m, MacroStore.getLoops(this), MacroStore.getSpeed(this), initialDelay);
    }

    public void play(MacroStore.Macro m, int loops, float spd, long initialDelay) {
        if (recording || scriptRunning) return;
        showPanel();
        stopPlayback();
        playing = true;
        playMacro = m;
        loopsTarget = Math.max(0, loops);
        loopsDone = 0;
        speed = spd <= 0 ? 1f : spd;
        setStatus("▶ Mulai…");
        h.postDelayed(() -> runStep(0), initialDelay);
    }

    public void stopPlayback() {
        boolean was = playing;
        playing = false;
        h.removeCallbacksAndMessages(null);
        if (was) {
            setStatus("Berhenti");
            toast("Pemutaran dihentikan");
        }
    }

    private void runStep(final int i) {
        if (!playing || playMacro == null) return;
        int n = playMacro.steps.size();
        if (i >= n) {
            loopsDone++;
            if (loopsTarget == 0 || loopsDone < loopsTarget) {
                h.postDelayed(() -> runStep(0), (long) (400 / speed));
            } else {
                playing = false;
                setStatus("Selesai ✓");
            }
            return;
        }
        String loopTxt = (loopsDone + 1) + "/" + (loopsTarget == 0 ? "∞" : String.valueOf(loopsTarget));
        setStatus("▶ " + loopTxt + " · " + (i + 1) + "/" + n);
        final MacroStore.Step s = playMacro.steps.get(i);
        h.postDelayed(() -> exec(s, () -> runStep(i + 1)), (long) (s.delay / speed));
    }

    private void exec(MacroStore.Step s, final Runnable next) {
        if (!playing) return;
        if ("back".equals(s.type) || "home".equals(s.type)) {
            performGlobalAction("home".equals(s.type) ? GLOBAL_ACTION_HOME : GLOBAL_ACTION_BACK);
            h.postDelayed(next, 60);
            return;
        }
        if (s.xs.length == 0) {
            h.post(next);
            return;
        }
        if (s.ts != null && s.ts.length == s.xs.length && s.xs.length >= 2) {
            dispatchTimed(s, speed, () -> h.post(next));
            return;
        }
        boolean ok = false;
        try {
            ok = dispatchGesture(buildGesture(s, speed), new GestureResultCallback() {
                @Override public void onCompleted(GestureDescription g) { h.post(next); }
                @Override public void onCancelled(GestureDescription g) { h.post(next); }
            }, null);
        } catch (Exception ignored) { }
        if (!ok) h.post(next);
    }

    // ---- Putar ulang gesture dgn timing asli (tahan joystick ikut benar) ----
    private void dispatchTimed(MacroStore.Step s, float spd, Runnable onDone) {
        if (spd <= 0) spd = 1f;
        java.util.List<long[]> segs = new ArrayList<>(); // {x0,y0,x1,y1,durMs} (koordinat dibulatkan)
        int n = s.xs.length;
        float cx = s.xs[0], cy = s.ys[0];
        for (int i = 1; i < n; i++) {
            long dt = (long) ((s.ts[i] - s.ts[i - 1]) / spd);
            if (dt < 1) dt = 1;
            float nx = s.xs[i], ny = s.ys[i];
            boolean hold = Math.hypot(nx - cx, ny - cy) < 2;
            // gabung tahanan berurutan jadi satu segmen
            if (hold && !segs.isEmpty()) {
                long[] prev = segs.get(segs.size() - 1);
                if (prev[0] == prev[2] && prev[1] == prev[3]) { // segmen sebelumnya juga tahan
                    prev[4] += dt;
                    continue;
                }
            }
            segs.add(new long[]{(long) cx, (long) cy, (long) nx, (long) ny, dt});
            cx = nx; cy = ny;
        }
        if (segs.isEmpty()) { onDone.run(); return; }
        dispatchSeg(0, null, segs, onDone);
    }

    private void dispatchSeg(final int i, final GestureDescription.StrokeDescription prev,
                             final java.util.List<long[]> segs, final Runnable onDone) {
        if (!playing && !scriptRunning && !recording) { onDone.run(); return; }
        long[] g = segs.get(i);
        final boolean more = i < segs.size() - 1;
        Path p = new Path();
        p.moveTo(g[0], g[1]);
        if (g[0] == g[2] && g[1] == g[3]) p.lineTo(g[0] + 0.5f, g[1]); // tahan: garis sangat pendek
        else p.lineTo(g[2], g[3]);
        long dur = Math.min(Math.max(1, g[4]), GestureDescription.getMaxGestureDuration());
        GestureDescription.StrokeDescription sd = (prev == null)
                ? new GestureDescription.StrokeDescription(p, 0, dur, more)
                : prev.continueStroke(p, 0, dur, more);
        GestureDescription gd = new GestureDescription.Builder().addStroke(sd).build();
        boolean ok = false;
        try {
            ok = dispatchGesture(gd, new GestureResultCallback() {
                @Override public void onCompleted(GestureDescription x) {
                    if (more) dispatchSeg(i + 1, sd, segs, onDone); else onDone.run();
                }
                @Override public void onCancelled(GestureDescription x) { onDone.run(); }
            }, null);
        } catch (Exception e) { ok = false; }
        if (!ok) onDone.run();
    }

    // ---------------- Ambil gambar acuan (📷) ----------------
    private void captureTemplate() {
        final CaptureService cs = CaptureService.instance;
        if (cs == null) {
            toast("Aktifkan dulu \"📷 Izin Layar\" di menu Script");
            try {
                Intent i = new Intent(this, ScriptActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Exception ignored) { }
            return;
        }
        if (panel != null) panel.setVisibility(View.INVISIBLE);
        h.postDelayed(() -> new Thread(() -> {
            Bitmap b = cs.grab();
            final boolean ok = b != null && Scripts.savePng(Scripts.shotFile(this), b);
            h.post(() -> {
                if (panel != null) panel.setVisibility(View.VISIBLE);
                if (!ok) {
                    toast("Gagal mengambil layar, coba lagi");
                    return;
                }
                Intent i = new Intent(this, CropActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            });
        }).start(), 500);
    }

    // ---------------- Script (ala .mcr) ----------------
    public boolean isScriptRunning() { return scriptRunning; }

    public void runScript(final String text, long initialDelay) {
        if (recording || playing || scriptRunning) {
            toast("Hentikan dulu yang sedang berjalan");
            return;
        }
        final ScriptEngine.Program prog;
        try {
            prog = ScriptEngine.parse(text);
        } catch (Exception e) {
            toast("Script error: " + e.getMessage());
            return;
        }
        showPanel();
        tplCache.clear();
        tplSize.clear();
        shotPx = null;
        scriptRunning = true;
        setStatus("▶ Script");
        scriptThread = new Thread(() -> {
            String err = null;
            try {
                Thread.sleep(initialDelay);
                ScriptEngine.run(prog, this);
            } catch (InterruptedException ignored) {
            } catch (Exception e) {
                err = e.getMessage();
            }
            final String fe = err;
            final boolean wasRunning = scriptRunning;
            scriptRunning = false;
            h.post(() -> {
                if (fe != null) {
                    setStatus("Error");
                    toast("Script error: " + fe);
                } else if (wasRunning) {
                    setStatus("Script selesai ✓");
                }
            });
        });
        scriptThread.start();
    }

    public void stopScript() {
        if (!scriptRunning) return;
        scriptRunning = false;
        if (scriptThread != null) scriptThread.interrupt();
        setStatus("Berhenti");
        toast("Script dihentikan");
    }

    /** Lakukan sentuhan dan tunggu sampai selesai (dipanggil dari thread script). */
    public void gestureSync(float[] xs, float[] ys, long dur) throws InterruptedException {
        MacroStore.Step st = new MacroStore.Step();
        st.xs = xs;
        st.ys = ys;
        st.duration = Math.max(1, dur);
        final GestureDescription gd = buildGesture(st, 1f);
        shotPx = null; // layar akan berubah setelah diketuk
        final CountDownLatch latch = new CountDownLatch(1);
        h.post(() -> {
            boolean ok = false;
            try {
                ok = dispatchGesture(gd, new GestureResultCallback() {
                    @Override public void onCompleted(GestureDescription g) { latch.countDown(); }
                    @Override public void onCancelled(GestureDescription g) { latch.countDown(); }
                }, null);
            } catch (Exception ignored) { }
            if (!ok) latch.countDown();
        });
        latch.await(st.duration + 3000, TimeUnit.MILLISECONDS);
    }

    /** Tekan-tahan di satu titik selama ms (untuk joystick arah). */
    public void holdSync(float x, float y, long ms) throws InterruptedException {
        ms = Math.max(1, Math.min(ms, GestureDescription.getMaxGestureDuration()));
        Path p = new Path();
        p.moveTo(Math.max(0, x), Math.max(0, y));
        p.lineTo(Math.max(0, x) + 0.5f, Math.max(0, y));
        final GestureDescription gd = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, ms)).build();
        shotPx = null;
        final CountDownLatch latch = new CountDownLatch(1);
        final long wait = ms;
        h.post(() -> {
            boolean ok = false;
            try {
                ok = dispatchGesture(gd, new GestureResultCallback() {
                    @Override public void onCompleted(GestureDescription g) { latch.countDown(); }
                    @Override public void onCancelled(GestureDescription g) { latch.countDown(); }
                }, null);
            } catch (Exception ignored) { }
            if (!ok) latch.countDown();
        });
        latch.await(wait + 2000, TimeUnit.MILLISECONDS);
    }

    public void doGlobal(String op) {
        final int a = "HOME".equals(op) ? GLOBAL_ACTION_HOME
                : "RECENTS".equals(op) ? GLOBAL_ACTION_RECENTS : GLOBAL_ACTION_BACK;
        h.post(() -> performGlobalAction(a));
    }

    /** Cari gambar acuan di layar. Mengembalikan titik tengahnya atau null. */
    public int[] findImage(String name, int sim) {
        CaptureService cs = CaptureService.instance;
        if (cs == null) throw new IllegalStateException("izin rekam layar belum aktif (menu Script → 📷 Izin Layar)");
        int[] tp = tplCache.get(name);
        if (tp == null) {
            Bitmap tpl = Scripts.loadImage(this, name);
            if (tpl == null) throw new IllegalStateException("gambar '" + name + "' belum ada");
            tp = new int[tpl.getWidth() * tpl.getHeight()];
            tpl.getPixels(tp, 0, tpl.getWidth(), 0, 0, tpl.getWidth(), tpl.getHeight());
            tplCache.put(name, tp);
            tplSize.put(name, new int[]{tpl.getWidth(), tpl.getHeight()});
            tpl.recycle();
        }
        int[] ts = tplSize.get(name);
        long now = SystemClock.uptimeMillis();
        if (shotPx == null || now - shotAt > SHOT_MAX_AGE) {
            Bitmap scr = cs.grab();
            if (scr == null) return null;
            shotW = scr.getWidth();
            shotH = scr.getHeight();
            int[] px = new int[shotW * shotH];
            scr.getPixels(px, 0, shotW, 0, 0, shotW, shotH);
            scr.recycle();
            shotPx = px;
            shotAt = SystemClock.uptimeMillis();
        }
        return ImageMatcher.find(shotPx, shotW, shotH, tp, ts[0], ts[1], sim);
    }

}
