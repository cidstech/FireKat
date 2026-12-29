package com.cidstech.firekat.ui;

import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;

/** Tablet tab strip: slanted tabs on black, as in Chrome for Android tablets. */
@SuppressWarnings("deprecation")
final class TabStrip extends HorizontalScrollView {
    private final BrowserActivity a;
    private final LinearLayout row;
    TabStrip(BrowserActivity a) {
        super(a);
        this.a = a;
        setBackgroundColor(0xFF111111);
        setHorizontalScrollBarEnabled(false);
        row = new LinearLayout(a);
        row.setGravity(Gravity.BOTTOM);
        addView(row, -2, -1);
    }
    void update() {
        // Reuse tab views where possible; pages report progress many times a second.
        if (row.getChildCount() != a.tabs.size() + 1) {
            row.removeAllViews();
            for (int i = 0; i < a.tabs.size(); i++) row.addView(new Item(), new LinearLayout.LayoutParams(Ui.dp(a, 210), Ui.dp(a, 38)));
            row.addView(Ui.button(a, Ic.PLUS, 0xFFCCCCCC, "New tab", v -> a.newTab(a.current != null && a.current.incognito)), Ui.dp(a, 48), Ui.dp(a, 38));
        }
        for (int i = 0; i < a.tabs.size(); i++) {
            Item it = (Item) row.getChildAt(i);
            boolean was = it.tab == a.current && it.sel;
            it.bind(a.tabs.get(i));
            if (it.sel && !was) post(() -> { if (it.getLeft() < getScrollX() || it.getRight() > getScrollX() + getWidth()) smoothScrollTo(it.getLeft() - Ui.dp(a, 60), 0); });
        }
    }
    private final class Item extends LinearLayout {
        Tab tab; boolean sel;
        final TextView title = new TextView(a);
        final ImageButton close = Ui.button(a, Ic.STOP, 0xFF888888, "Close tab", v -> a.closeTab(tab));
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path = new Path();
        Item() {
            super(a);
            setWillNotDraw(false);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(Ui.dp(a, 22), Ui.dp(a, 4), Ui.dp(a, 16), 0);
            title.setSingleLine();
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setTextSize(14);
            addView(title, new LayoutParams(0, -2, 1));
            close.setPadding(Ui.dp(a, 7), Ui.dp(a, 7), Ui.dp(a, 7), Ui.dp(a, 7));
            close.setScaleType(ImageView.ScaleType.FIT_CENTER);
            addView(close, Ui.dp(a, 30), Ui.dp(a, 30));
            setOnClickListener(v -> a.select(tab));
        }
        void bind(Tab t) {
            boolean s = t == a.current;
            String l = t.loading ? "Loading\u2026" : t.label();
            if (t != tab || s != sel || !l.contentEquals(title.getText())) { tab = t; sel = s; title.setText(l); title.setTextColor(!s ? 0xFFAAAAAA : t.incognito ? 0xFFEEEEEE : 0xFF333333); invalidate(); }
        }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), k = Ui.dp(a, 14), top = Ui.dp(a, 4);
            path.rewind();
            path.moveTo(0, h); path.cubicTo(k * .6f, h, k * .5f, top, k * 1.2f, top); path.lineTo(w - k * 1.2f, top); path.cubicTo(w - k * .5f, top, w - k * .6f, h, w, h); path.close();
            p.setColor(tab != null && tab.incognito ? (sel ? 0xFF45494E : 0xFF26282B) : sel ? 0xFFF6F6F6 : 0xFF3A3A3A);
            c.drawPath(path, p);
        }
    }
}
