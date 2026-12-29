package com.cidstech.firekat.ui;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Holo action icons drawn from paths on a 24-unit grid, so one definition is crisp at every density. */
final class Ic extends Drawable {
    static final String BACK = "S M15 4 L7 12 L15 20";
    static final String FORWARD = "S M9 4 L17 12 L9 20";
    static final String RELOAD = "S M19 12 C19 16 16 19 12 19 C8 19 5 16 5 12 C5 8 8 5 12 5 C14.5 5 16.5 6 18 8 M18.5 3.5 L18.5 8.5 L13.5 8.5";
    static final String STOP = "S M6 6 L18 18 M18 6 L6 18";
    static final String HOME = "S M4 12 L12 4.5 L20 12 M6.5 10.5 L6.5 19.5 L17.5 19.5 L17.5 10.5";
    static final String STAR = "S M12 3.5 L14.6 9.2 L20.8 9.9 L16.2 14.1 L17.5 20.2 L12 17.1 L6.5 20.2 L7.8 14.1 L3.2 9.9 L9.4 9.2 Z";
    static final String STAR_ON = "F M12 3.5 L14.6 9.2 L20.8 9.9 L16.2 14.1 L17.5 20.2 L12 17.1 L6.5 20.2 L7.8 14.1 L3.2 9.9 L9.4 9.2 Z";
    static final String MENU = "F M10.4 4 L13.6 4 L13.6 7.2 L10.4 7.2 Z M10.4 10.4 L13.6 10.4 L13.6 13.6 L10.4 13.6 Z M10.4 16.8 L13.6 16.8 L13.6 20 L10.4 20 Z";
    static final String PLUS = "S M12 5 L12 19 M5 12 L19 12";
    static final String LOCK = "F M6 11 L7.5 11 L7.5 8.5 C7.5 5.8 9.4 4 12 4 C14.6 4 16.5 5.8 16.5 8.5 L16.5 11 L18 11 L18 20 L6 20 Z M9.5 11 L14.5 11 L14.5 8.5 C14.5 7 13.5 6 12 6 C10.5 6 9.5 7 9.5 8.5 Z";
    static final String GLOBE = "S M12 4 C16.4 4 20 7.6 20 12 C20 16.4 16.4 20 12 20 C7.6 20 4 16.4 4 12 C4 7.6 7.6 4 12 4 M12 4 C8.5 8 8.5 16 12 20 M12 4 C15.5 8 15.5 16 12 20 M4.5 9.5 L19.5 9.5 M4.5 14.5 L19.5 14.5";
    static final String SEARCH = "S M10.5 5 C13.5 5 16 7.5 16 10.5 C16 13.5 13.5 16 10.5 16 C7.5 16 5 13.5 5 10.5 C5 7.5 7.5 5 10.5 5 M14.6 14.6 L20 20";
    static final String UP = "S M5 15 L12 8 L19 15";
    static final String DOWN = "S M5 9 L12 16 L19 9";
    static final String SHIELD = "S M12 3.5 L19 6 L19 12 C19 16 16 19 12 20.5 C8 19 5 16 5 12 L5 6 Z";

    static final String BOX = "S M5 5 L19 5 L19 19 L5 19 Z";
    static final String BOX_ON = "S M5 5 L19 5 L19 19 L5 19 Z M8 12 L11 15.5 L16.5 8.5";

    private final Path path = new Path();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int size;

    Ic(Context c, String def, int color) { this(c, def, color, 32); }

    Ic(Context c, String def, int color, int dp) {
        size = Ui.dp(c, dp);
        paint.setColor(color);
        paint.setStyle(def.charAt(0) == 'S' ? Paint.Style.STROKE : Paint.Style.FILL);
        paint.setStrokeWidth(2f);
        path.setFillType(Path.FillType.EVEN_ODD);
        String[] t = def.split(" ");
        for (int i = 1; i < t.length;) {
            char op = t[i].charAt(0);
            float x = op == 'Z' ? 0 : Float.parseFloat(t[i].substring(1));
            float y = op == 'Z' ? 0 : Float.parseFloat(t[i + 1]);
            switch (op) {
                case 'M': path.moveTo(x, y); i += 2; break;
                case 'L': path.lineTo(x, y); i += 2; break;
                case 'C': path.cubicTo(x, y, f(t[i + 2]), f(t[i + 3]), f(t[i + 4]), f(t[i + 5])); i += 6; break;
                default: path.close(); i++;
            }
        }
    }
    private static float f(String s) { return Float.parseFloat(s); }

    @Override public void draw(Canvas c) {
        Rect b = getBounds();
        c.save();
        c.translate(b.left, b.top);
        c.scale(b.width() / 24f, b.height() / 24f);
        c.drawPath(path, paint);
        c.restore();
    }
    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }
    @Override public void setAlpha(int a) { paint.setAlpha(a); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter f) { paint.setColorFilter(f); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
