package id.mager.recorder;

import android.graphics.Bitmap;

/** Mencari gambar acuan (template) di dalam tangkapan layar. */
public class ImageMatcher {

    /**
     * @param sim kemiripan minimal 1–100 (%). 100 = harus persis.
     * @return titik tengah gambar yang ditemukan (koordinat layar asli), atau null.
     */
    public static int[] find(Bitmap screen, Bitmap tpl, int sim) {
        if (screen == null || tpl == null) return null;
        sim = Math.max(1, Math.min(100, sim));

        // Perkecil 2x supaya cepat (kalau gambar acuannya cukup besar)
        int f = (tpl.getWidth() >= 16 && tpl.getHeight() >= 16) ? 2 : 1;
        Bitmap s = f == 1 ? screen
                : Bitmap.createScaledBitmap(screen, Math.max(1, screen.getWidth() / f), Math.max(1, screen.getHeight() / f), true);
        Bitmap t = f == 1 ? tpl
                : Bitmap.createScaledBitmap(tpl, Math.max(1, tpl.getWidth() / f), Math.max(1, tpl.getHeight() / f), true);

        int sw = s.getWidth(), sh = s.getHeight();
        int tw = t.getWidth(), th = t.getHeight();
        if (tw > sw || th > sh) return null;

        int[] sp = new int[sw * sh];
        s.getPixels(sp, 0, sw, 0, 0, sw, sh);
        int[] tp = new int[tw * th];
        t.getPixels(tp, 0, tw, 0, 0, tw, th);
        if (s != screen) s.recycle();
        if (t != tpl) t.recycle();

        int tol = 18 + (100 - sim) * 2;           // toleransi warna per kanal
        int n = tw * th;
        int allowed = n * (100 - sim) / 100;       // piksel boleh beda

        // Titik sampel tersebar untuk penyaringan cepat
        int sc = Math.min(n, 48);
        int[] samp = new int[sc];
        for (int i = 0; i < sc; i++) {
            double fr = (i * 0.6180339887) % 1.0;
            samp[i] = Math.min(n - 1, (int) (fr * n));
        }
        int sampAllowed = sc * (100 - sim) / 100;

        for (int y = 0; y <= sh - th; y++) {
            for (int x = 0; x <= sw - tw; x++) {
                int miss = 0;
                boolean ok = true;
                for (int k = 0; k < sc; k++) {
                    int ti = samp[k];
                    int tx = ti % tw, ty = ti / tw;
                    if (!close(sp[(y + ty) * sw + x + tx], tp[ti], tol)) {
                        if (++miss > sampAllowed) { ok = false; break; }
                    }
                }
                if (!ok) continue;

                miss = 0;
                outer:
                for (int ty = 0; ty < th; ty++) {
                    int row = (y + ty) * sw + x;
                    int trow = ty * tw;
                    for (int tx = 0; tx < tw; tx++) {
                        if (!close(sp[row + tx], tp[trow + tx], tol)) {
                            if (++miss > allowed) { ok = false; break outer; }
                        }
                    }
                }
                if (ok) return new int[]{(x + tw / 2) * f, (y + th / 2) * f};
            }
        }
        return null;
    }

    private static boolean close(int a, int b, int tol) {
        return Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)) <= tol
                && Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)) <= tol
                && Math.abs((a & 255) - (b & 255)) <= tol;
    }
}
