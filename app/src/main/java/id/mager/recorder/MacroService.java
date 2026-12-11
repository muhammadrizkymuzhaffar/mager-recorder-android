package id.mager.recorder;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.Intent;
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
import java.util.List;
import java.util.Locale;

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
        if (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN && (playing || recording)) {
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
    }

    public boolean isRecording() { return recording; }
    public boolean isPlaying() { return playing; }

    // ---------------- Panel melayang ----------------
    private TextView panelButton(String label, int color, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(20);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(9), dp(6), dp(9), dp(6));
        if (l != null) t.setOnClickListener(l);
        return t;
    }

    public void showPanel() {
        if (wm == null || panel != null) return;
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE6202833);
        bg.setCornerRadius(dp(26));
        panel.setBackground(bg);
        panel.setPadding(dp(6), dp(2), dp(6), dp(2));

        TextView handle = panelButton("☰", 0xFFB0BEC5, null);
        handle.setOnTouchListener(new View.OnTouchListener() {
            int startX, startY;
            float downX, downY;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = panelLp.x;
                        startY = panelLp.y;
                        downX = e.getRawX();
                        downY = e.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        panelLp.x = startX + (int) (e.getRawX() - downX);
                        panelLp.y = startY + (int) (e.getRawY() - downY);
                        try { wm.updateViewLayout(panel, panelLp); } catch (Exception ignored) { }
                        return true;
                    default:
                        return true;
                }
            }
        });
        panel.addView(handle);
        panel.addView(panelButton("⏺", 0xFFFF5252, v -> startRecording()));
        panel.addView(panelButton("⏹", 0xFFFFFFFF, v -> stopAll()));
        panel.addView(panelButton("▶", 0xFF69F0AE, v -> playSelected(300)));
        panel.addView(panelButton("◀", 0xFFFFFFFF, v -> global("back")));
        panel.addView(panelButton("⌂", 0xFFFFFFFF, v -> global("home")));
        panel.addView(panelButton("✕", 0xFFB0BEC5, v -> hidePanel()));

        status = new TextView(this);
        status.setTextColor(0xFFECEFF1);
        status.setTextSize(11);
        status.setPadding(dp(4), 0, dp(8), 0);
        status.setText("Siap");
        panel.addView(status);

        panelLp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        panelLp.gravity = Gravity.TOP | Gravity.START;
        panelLp.x = dp(8);
        panelLp.y = dp(140);
        try {
            wm.addView(panel, panelLp);
        } catch (Exception e) {
            panel = null;
            toast("Gagal menampilkan panel");
        }
    }

    public void hidePanel() {
        stopAll();
        if (panel != null) {
            try { wm.removeView(panel); } catch (Exception ignored) { }
            panel = null;
            status = null;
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
    }

    // ---------------- Merekam ----------------
    public void startRecording() {
        if (recording || playing || wm == null) return;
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
        private final List<float[]> pts = new ArrayList<>();
        private long downAt;

        RecordView(Context c) {
            super(c);
            setBackgroundColor(0x14FF1744);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = e.getRawX();
            float y = e.getRawY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    pts.clear();
                    downAt = SystemClock.uptimeMillis();
                    pts.add(new float[]{x, y});
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (!pts.isEmpty()) {
                        float[] last = pts.get(pts.size() - 1);
                        if (Math.hypot(x - last[0], y - last[1]) > dp(6)) pts.add(new float[]{x, y});
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (pts.isEmpty()) break;
                    float[] last = pts.get(pts.size() - 1);
                    if (Math.hypot(x - last[0], y - last[1]) > 1) pts.add(new float[]{x, y});
                    long now = SystemClock.uptimeMillis();
                    MacroStore.Step s = new MacroStore.Step();
                    s.type = "gesture";
                    s.delay = Math.max(0, downAt - lastTime);
                    s.duration = Math.max(1, now - downAt);
                    s.xs = new float[pts.size()];
                    s.ys = new float[pts.size()];
                    for (int i = 0; i < pts.size(); i++) {
                        s.xs[i] = pts.get(i)[0];
                        s.ys[i] = pts.get(i)[1];
                    }
                    lastTime = now;
                    recSteps.add(s);
                    pts.clear();
                    setStatus("● Rekam: " + recSteps.size());
                    passThrough(s);
                    break;
                case MotionEvent.ACTION_CANCEL:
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
        if (recording) return;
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
        boolean ok = false;
        try {
            ok = dispatchGesture(buildGesture(s, speed), new GestureResultCallback() {
                @Override public void onCompleted(GestureDescription g) { h.post(next); }
                @Override public void onCancelled(GestureDescription g) { h.post(next); }
            }, null);
        } catch (Exception ignored) { }
        if (!ok) h.post(next);
    }
}
