package id.mager.recorder;

/**
 * Inti pencocokan gambar (tanpa ketergantungan Android, supaya bisa diuji di PC).
 * Metode: korelasi silang ternormalisasi (NCC) pada warna RGB,
 * pencarian kasar di gambar yang diperkecil lalu diperhalus di ukuran asli.
 */
public class MatchCore {

    /** Hasil: {x, y, skor*1000} titik tengah, atau null bila skor &lt; sim%. */
    public static int[] find(int[] sp, int sw, int sh, int[] tp, int tw, int th, int sim) {
        if (tw > sw || th > sh || tw < 2 || th < 2) return null;
        double thr = Math.max(0.3, Math.min(0.995, sim / 100.0));

        int min = Math.min(tw, th);
        int f = min >= 28 ? 4 : (min >= 14 ? 2 : 1);

        int csw = sw / f, csh = sh / f, ctw = tw / f, cth = th / f;
        int[] cs = f == 1 ? sp : down(sp, sw, sh, f);
        int[] ct = f == 1 ? tp : down(tp, tw, th, f);

        // --- pencarian kasar: simpan 6 kandidat terbaik yang saling berjauhan ---
        final int K = 6;
        double[] bs = new double[K];
        int[] bx = new int[K], by = new int[K];
        for (int i = 0; i < K; i++) bs[i] = -2;
        double[] tstat = stats(ct, ctw, cth);
        for (int y = 0; y <= csh - cth; y++) {
            for (int x = 0; x <= csw - ctw; x++) {
                double s = ncc(cs, csw, x, y, ct, ctw, cth, tstat);
                if (s <= bs[K - 1]) continue;
                // gabungkan dengan kandidat yang berdekatan
                int near = -1;
                for (int i = 0; i < K; i++) {
                    if (bs[i] > -2 && Math.abs(bx[i] - x) <= Math.max(1, ctw / 2) && Math.abs(by[i] - y) <= Math.max(1, cth / 2)) {
                        near = i;
                        break;
                    }
                }
                if (near >= 0) {
                    if (s > bs[near]) {
                        bs[near] = s; bx[near] = x; by[near] = y;
                        sort(bs, bx, by);
                    }
                    continue;
                }
                bs[K - 1] = s; bx[K - 1] = x; by[K - 1] = y;
                sort(bs, bx, by);
            }
        }

        // --- perhalus di ukuran asli ---
        double[] fstat = stats(tp, tw, th);
        double best = -2;
        int fx = 0, fy = 0;
        int r = f + 1;
        for (int i = 0; i < K; i++) {
            if (bs[i] <= -2 || bs[i] < thr - 0.25) continue;
            int x0 = bx[i] * f, y0 = by[i] * f;
            for (int y = Math.max(0, y0 - r); y <= Math.min(sh - th, y0 + r); y++) {
                for (int x = Math.max(0, x0 - r); x <= Math.min(sw - tw, x0 + r); x++) {
                    double s = ncc(sp, sw, x, y, tp, tw, th, fstat);
                    if (s > best) { best = s; fx = x; fy = y; }
                }
            }
        }
        if (best < thr) return null;
        return new int[]{fx + tw / 2, fy + th / 2, (int) Math.round(best * 1000)};
    }

    private static void sort(double[] s, int[] x, int[] y) {
        for (int i = 1; i < s.length; i++) {
            for (int j = i; j > 0 && s[j] > s[j - 1]; j--) {
                double ts = s[j]; s[j] = s[j - 1]; s[j - 1] = ts;
                int t = x[j]; x[j] = x[j - 1]; x[j - 1] = t;
                t = y[j]; y[j] = y[j - 1]; y[j - 1] = t;
            }
        }
    }

    /** {rata-rata, simpangan baku} semua kanal RGB template. */
    private static double[] stats(int[] t, int tw, int th) {
        double sum = 0, sum2 = 0;
        int n = tw * th;
        for (int i = 0; i < n; i++) {
            int p = t[i];
            int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
            sum += r + g + b;
            sum2 += r * r + g * g + b * b;
        }
        double n3 = n * 3.0;
        double m = sum / n3;
        double v = Math.max(0, sum2 / n3 - m * m);
        return new double[]{m, Math.sqrt(v)};
    }

    private static double ncc(int[] s, int sw, int x, int y, int[] t, int tw, int th, double[] ts) {
        double sum = 0, sum2 = 0, cross = 0;
        for (int ty = 0; ty < th; ty++) {
            int row = (y + ty) * sw + x;
            int trow = ty * tw;
            for (int tx = 0; tx < tw; tx++) {
                int a = s[row + tx], b = t[trow + tx];
                int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
                int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
                sum += ar + ag + ab;
                sum2 += ar * ar + ag * ag + ab * ab;
                cross += ar * br + ag * bg + ab * bb;
            }
        }
        double n3 = tw * th * 3.0;
        double ms = sum / n3;
        double vs = sum2 / n3 - ms * ms;
        double sdT = ts[1];
        if (sdT < 2 || vs < 4) {
            // gambar polos: bandingkan rata-rata warnanya saja
            return 1.0 - Math.min(1.0, Math.abs(ms - ts[0]) / 64.0) - (vs >= 4 || sdT >= 2 ? 0.5 : 0);
        }
        double cov = cross / n3 - ms * ts[0];
        return cov / (Math.sqrt(vs) * sdT);
    }

    /** Perkecil dengan rata-rata kotak f×f. */
    static int[] down(int[] p, int w, int h, int f) {
        int nw = w / f, nh = h / f;
        int[] o = new int[nw * nh];
        int ff = f * f;
        for (int y = 0; y < nh; y++) {
            for (int x = 0; x < nw; x++) {
                int r = 0, g = 0, b = 0;
                for (int dy = 0; dy < f; dy++) {
                    int row = (y * f + dy) * w + x * f;
                    for (int dx = 0; dx < f; dx++) {
                        int c = p[row + dx];
                        r += (c >> 16) & 255;
                        g += (c >> 8) & 255;
                        b += c & 255;
                    }
                }
                o[y * nw + x] = 0xFF000000 | ((r / ff) << 16) | ((g / ff) << 8) | (b / ff);
            }
        }
        return o;
    }
}
