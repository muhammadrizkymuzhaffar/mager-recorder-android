package id.mager.recorder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.nio.ByteBuffer;

/** Layanan rekam layar (MediaProjection) untuk fitur IF IMAGE / ambil gambar. */
public class CaptureService extends Service {

    public static final String EXTRA_CODE = "code";
    public static final String EXTRA_DATA = "data";

    public static volatile CaptureService instance;

    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private HandlerThread thread;
    private final Object lock = new Object();
    private Image latest;
    private Handler bg;
    private int curW, curH, curDpi;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    private void startAsForeground() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel("capture", "Deteksi Gambar", NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this, "capture");
        } else {
            b = new Notification.Builder(this);
        }
        b.setContentTitle("Mager Recorder")
                .setContentText("Deteksi gambar (rekam layar) aktif")
                .setSmallIcon(R.drawable.ic_launcher)
                .setOngoing(true);
        Notification n = b.build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(7, n);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startAsForeground();
        if (intent == null || projection != null) return START_NOT_STICKY;
        int code = intent.getIntExtra(EXTRA_CODE, 0);
        Intent data = intent.getParcelableExtra(EXTRA_DATA);
        if (data == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            projection = mpm.getMediaProjection(code, data);
            if (projection == null) {
                stopSelf();
                return START_NOT_STICKY;
            }
            thread = new HandlerThread("mager-capture");
            thread.start();
            bg = new Handler(thread.getLooper());

            projection.registerCallback(new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    new Handler(Looper.getMainLooper()).post(() -> stopSelf());
                }
            }, bg);

            DisplayMetrics dm = new DisplayMetrics();
            ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(dm);
            int w = dm.widthPixels, h = dm.heightPixels;
            curW = w;
            curH = h;
            curDpi = dm.densityDpi;

            reader = newReader(w, h);

            display = projection.createVirtualDisplay("mager", w, h, dm.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, bg);
            instance = this;
        } catch (Exception e) {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private ImageReader newReader(int w, int h) {
        ImageReader r0 = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3);
        r0.setOnImageAvailableListener(r -> {
            Image img = null;
            try {
                img = r.acquireLatestImage();
            } catch (Exception ignored) { }
            if (img != null) {
                synchronized (lock) {
                    if (r != reader) {
                        img.close();
                        return;
                    }
                    if (latest != null) latest.close();
                    latest = img;
                }
            }
        }, bg);
        return r0;
    }

    /** Kalau layar diputar (tegak <-> miring), sesuaikan ukuran rekaman. */
    private void resizeIfNeeded() {
        if (display == null || reader == null) return;
        try {
            DisplayMetrics dm = new DisplayMetrics();
            ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(dm);
            int w = dm.widthPixels, h = dm.heightPixels;
            if (w == curW && h == curH) return;
            ImageReader old;
            synchronized (lock) {
                old = reader;
                reader = newReader(w, h);
                if (latest != null) latest.close();
                latest = null;
                curW = w;
                curH = h;
            }
            display.resize(w, h, curDpi);
            display.setSurface(reader.getSurface());
            try { old.close(); } catch (Exception ignored) { }
            Thread.sleep(250); // tunggu gambar pertama dengan ukuran baru
        } catch (Exception ignored) { }
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (bg != null) bg.post(this::resizeIfNeeded);
    }

    /** Ambil tangkapan layar terbaru (boleh dipanggil dari thread mana pun). */
    public Bitmap grab() {
        resizeIfNeeded();
        synchronized (lock) {
            if (latest == null) return null;
            try {
                Image.Plane pl = latest.getPlanes()[0];
                ByteBuffer buf = pl.getBuffer();
                int ps = pl.getPixelStride();
                int rs = pl.getRowStride();
                int iw = latest.getWidth(), ih = latest.getHeight();
                if (iw != curW || ih != curH) return null;
                buf.rewind();
                if (ps == 4 && rs % 4 == 0 && buf.remaining() >= rs * ih) {
                    Bitmap full = Bitmap.createBitmap(rs / 4, ih, Bitmap.Config.ARGB_8888);
                    full.copyPixelsFromBuffer(buf);
                    buf.rewind();
                    if (full.getWidth() == iw) return full;
                    Bitmap c = Bitmap.createBitmap(full, 0, 0, iw, ih);
                    full.recycle();
                    return c;
                }
                int[] px = new int[iw * ih];
                int limit = buf.limit();
                for (int y = 0; y < ih; y++) {
                    int off = y * rs;
                    int o = y * iw;
                    for (int x = 0; x < iw; x++) {
                        int i = off + x * ps;
                        if (i + 2 >= limit) break;
                        int r = buf.get(i) & 255, g = buf.get(i + 1) & 255, b = buf.get(i + 2) & 255;
                        px[o + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
                    }
                }
                return Bitmap.createBitmap(px, iw, ih, Bitmap.Config.ARGB_8888);
            } catch (Exception e) {
                return null;
            }
        }
    }

    @Override
    public void onDestroy() {
        instance = null;
        try { if (display != null) display.release(); } catch (Exception ignored) { }
        synchronized (lock) {
            try { if (latest != null) latest.close(); } catch (Exception ignored) { }
            latest = null;
        }
        try { if (reader != null) reader.close(); } catch (Exception ignored) { }
        try { if (projection != null) projection.stop(); } catch (Exception ignored) { }
        if (thread != null) thread.quitSafely();
        stopForeground(true);
        super.onDestroy();
    }
}
