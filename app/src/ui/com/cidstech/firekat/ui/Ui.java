package com.cidstech.firekat.ui;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.view.View;
import android.widget.ImageButton;
import android.widget.Toast;

/** Shared Holo look: colours, press states, small view helpers. */
@SuppressWarnings("deprecation")
final class Ui {
    static final int BLUE = 0xFF33B5E5, INK = 0xFF555555, CHOC = 0xFF4A251A;

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static boolean tablet(Context c) {
        Configuration cf = c.getResources().getConfiguration();
        if (android.os.Build.VERSION.SDK_INT >= 13) return cf.smallestScreenWidthDp >= 600;
        return (cf.screenLayout & Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE;
    }

    static Drawable press(Drawable normal) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] {android.R.attr.state_pressed}, new ColorDrawable(0x6633B5E5));
        s.addState(new int[] {android.R.attr.state_focused}, new ColorDrawable(0x4433B5E5));
        s.addState(new int[0], normal == null ? new ColorDrawable(Color.TRANSPARENT) : normal);
        return s;
    }

    static ImageButton button(Context c, String icon, int color, String label, View.OnClickListener l) {
        ImageButton b = new ImageButton(c);
        b.setImageDrawable(new Ic(c, icon, color, 28));
        b.setBackgroundDrawable(press(null));
        b.setContentDescription(label);
        b.setOnClickListener(l);
        b.setOnLongClickListener(v -> { toast(c, label); return true; });
        return b;
    }

    static GradientDrawable box(int fill, int stroke, float radiusPx, int strokePx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        if (strokePx > 0) g.setStroke(strokePx, stroke);
        return g;
    }

    static GradientDrawable vertical(int top, int bottom) {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {top, bottom});
    }

    static void toast(Context c, CharSequence s) { Toast.makeText(c, s, Toast.LENGTH_SHORT).show(); }

    static String host(String url) {
        try {
            String h = android.net.Uri.parse(url).getHost();
            return h == null ? "" : h.startsWith("www.") ? h.substring(4) : h;
        } catch (Exception e) { return ""; }
    }

    static void immersive(Activity a, boolean on) {
        View d = a.getWindow().getDecorView();
        int full = android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN;
        if (on) a.getWindow().addFlags(full); else a.getWindow().clearFlags(full);
        int sdk = android.os.Build.VERSION.SDK_INT;
        // LOW_PROFILE dims the nav bar on 4.0-4.3; 4.4+ can hide it completely.
        if (sdk >= 14) d.setSystemUiVisibility(!on ? 0 : sdk >= 19 ? 0x1706 : 1);
    }
}
