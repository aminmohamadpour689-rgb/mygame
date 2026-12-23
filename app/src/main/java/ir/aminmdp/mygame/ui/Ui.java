package ir.aminmdp.mygame.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small helpers for building the programmatic UI. */
public final class Ui {

    private Ui() {}

    public static final int BG = 0xFF08161F;
    public static final int PANEL = 0xF0102A3E;
    public static final int PANEL_LIGHT = 0xCC1A3B56;
    public static final int CARD = 0xB8123047;
    public static final int BLUE = 0xFF1E8FE0;
    public static final int BLUE_DARK = 0xFF0A5A9C;
    public static final int GOLD = 0xFFFFC53D;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int SUB = 0xFFB5C7D9;
    public static final int GREEN = 0xFF3CCB7F;
    public static final int RED = 0xFFE85D5D;
    public static final int ORANGE = 0xFFFF9F43;

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static Drawable round(int fill, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static Drawable round(int fill, float radiusDp, int strokeColor, float strokeDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(dp(c, strokeDp), strokeColor);
        return g;
    }

    public static Drawable gradient(int top, int bottom, float radiusDp, int strokeColor, float strokeDp, Context c) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, radiusDp));
        if (strokeColor != 0) g.setStroke(dp(c, strokeDp), strokeColor);
        return g;
    }

    public static Drawable oval(int fill, int strokeColor, float strokeDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(fill);
        if (strokeColor != 0) g.setStroke(dp(c, strokeDp), strokeColor);
        return g;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView title(Context c, String s, float sp) {
        TextView t = text(c, s, sp, TEXT, true);
        t.setShadowLayer(6f, 0f, 2f, 0xAA000000);
        return t;
    }

    public static TextView button(Context c, String label, boolean primary, View.OnClickListener click) {
        TextView b = new TextView(c);
        b.setText(label);
        b.setTextSize(primary ? 16f : 14f);
        b.setTextColor(primary ? 0xFF04202E : TEXT);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setAllCaps(false);
        b.setClickable(true);
        b.setFocusable(true);
        b.setPadding(dp(c, 18), dp(c, 10), dp(c, 18), dp(c, 10));
        Drawable bg;
        if (primary) {
            bg = gradient(0xFFFFD45C, 0xFFF2A51D, 14f, 0x33FFFFFF, 1.5f, c);
        } else {
            bg = gradient(0xFF2A8FD8, 0xFF115E9E, 12f, 0x55FFFFFF, 1.2f, c);
        }
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), bg, null));
        b.setOnClickListener(click);
        b.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().cancel();
                    v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(70).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().cancel();
                    v.animate().scaleX(1f).scaleY(1f).setDuration(110).start();
                    break;
                default:
                    break;
            }
            return false;
        });
        return b;
    }

    public static TextView smallButton(Context c, String label, View.OnClickListener click) {
        TextView b = new TextView(c);
        b.setText(label);
        b.setTextSize(13f);
        b.setTextColor(TEXT);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setClickable(true);
        b.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8));
        Drawable bg = gradient(0xFF254A66, 0xFF15304A, 10f, 0x44FFFFFF, 1f, c);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), bg, null));
        b.setOnClickListener(click);
        b.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().cancel();
                    v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(70).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().cancel();
                    v.animate().scaleX(1f).scaleY(1f).setDuration(110).start();
                    break;
                default:
                    break;
            }
            return false;
        });
        return b;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    public static LinearLayout.LayoutParams match() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT);
    }

    public static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }
}
