package id.mager.recorder;

import android.graphics.Bitmap;

/** Mencari gambar acuan (template) di dalam tangkapan layar. */
public class ImageMatcher {

    /**
     * @param sim kemiripan minimal (%) — 92 disarankan.
     * @return titik tengah gambar yang ditemukan (koordinat layar asli), atau null.
     */
    public static int[] find(Bitmap screen, Bitmap tpl, int sim) {
        if (screen == null || tpl == null) return null;
        int sw = screen.getWidth(), sh = screen.getHeight();
        int tw = tpl.getWidth(), th = tpl.getHeight();
        if (tw > sw || th > sh) return null;
        int[] sp = new int[sw * sh];
        screen.getPixels(sp, 0, sw, 0, 0, sw, sh);
        int[] tp = new int[tw * th];
        tpl.getPixels(tp, 0, tw, 0, 0, tw, th);
        int[] r = MatchCore.find(sp, sw, sh, tp, tw, th, sim);
        return r == null ? null : new int[]{r[0], r[1]};
    }

    /** Versi cepat: piksel layar & template sudah disiapkan. */
    public static int[] find(int[] sp, int sw, int sh, int[] tp, int tw, int th, int sim) {
        int[] r = MatchCore.find(sp, sw, sh, tp, tw, th, sim);
        return r == null ? null : new int[]{r[0], r[1]};
    }

    /** Untuk uji: posisi & skor terbaik {x, y, skor*1000}, walau di bawah batas. */
    public static int[] best(Bitmap screen, Bitmap tpl) {
        int sw = screen.getWidth(), sh = screen.getHeight();
        int tw = tpl.getWidth(), th = tpl.getHeight();
        if (tw > sw || th > sh) return null;
        int[] sp = new int[sw * sh];
        screen.getPixels(sp, 0, sw, 0, 0, sw, sh);
        int[] tp = new int[tw * th];
        tpl.getPixels(tp, 0, tw, 0, 0, tw, th);
        int[] r = MatchCore.find(sp, sw, sh, tp, tw, th, 1);
        return r != null ? r : new int[]{0, 0, 0};
    }
}
