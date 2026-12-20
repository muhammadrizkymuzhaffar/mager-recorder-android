package id.mager.recorder;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Komponen tampilan bersama: warna, tombol membulat, kartu, bar bawah. */
public class Ui {

    public static final int BG = 0xFFF2F4F8;
    public static final int CARD = 0xFFFFFFFF;
    public static final int TEXT = 0xFF1F2937;
    public static final int MUTED = 0xFF6B7280;
    public static final int PRIMARY = 0xFF4F46E5;   // indigo
    public static final int PRIMARY_SOFT = 0xFFE0E7FF;
    public static final int GREEN = 0xFF16A34A;
    public static final int GREEN_SOFT = 0xFFDCFCE7;
    public static final int RED = 0xFFDC2626;
    public static final int RED_SOFT = 0xFFFEE2E2;
    public static final int GRAY_SOFT = 0xFFF1F5F9;

    public static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    /** Tombol membulat dengan efek sentuh. */
    public static TextView button(Context c, String text, int bg, int fg, View.OnClickListener l) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextColor(fg);
        t.setTextSize(15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 52));
        t.setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10));
        GradientDrawable shape = round(bg, dp(c, 14));
        int ripple = (fg & 0x00FFFFFF) | 0x33000000;
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), shape, null));
        t.setClickable(true);
        t.setFocusable(true);
        if (l != null) t.setOnClickListener(l);
        return t;
    }

    /** Tombol kecil (chip) untuk sisip perintah. */
    public static TextView chip(Context c, String text, View.OnClickListener l) {
        TextView t = button(c, text, PRIMARY_SOFT, PRIMARY, l);
        t.setTextSize(13);
        t.setMinHeight(dp(c, 40));
        t.setPadding(dp(c, 14), dp(c, 6), dp(c, 14), dp(c, 6));
        return t;
    }

    public static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w);
    }

    public static LinearLayout.LayoutParams fullWidth(Context c, int topMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, topMarginDp);
        return lp;
    }

    public static void gap(View v, int leftDp, int rightDp) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
        if (lp == null) lp = weight(1f);
        lp.leftMargin = dp(v.getContext(), leftDp);
        lp.rightMargin = dp(v.getContext(), rightDp);
        v.setLayoutParams(lp);
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(CARD, dp(c, 18)));
        l.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        l.setElevation(dp(c, 1));
        return l;
    }

    public static TextView text(Context c, String s, int sizeSp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** Bar bawah yang menempel di dasar layar (mudah dijangkau jempol). */
    public static LinearLayout bottomBar(Context c) {
        LinearLayout bar = new LinearLayout(c);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(CARD);
        bar.setElevation(dp(c, 8));
        bar.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 14));
        return bar;
    }

    public static LinearLayout row(Context c) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }
}
