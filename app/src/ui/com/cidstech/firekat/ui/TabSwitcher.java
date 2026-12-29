package com.cidstech.firekat.ui;

import android.animation.*;
import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import com.cidstech.firekat.R;
import java.util.ArrayList;

/** Phone tab switcher: a stack of tilted cards. Drag to scroll, flick a card sideways to close it. */
@SuppressWarnings("deprecation")
final class TabSwitcher extends FrameLayout {
    private final BrowserActivity a;
    private final ArrayList<Card> cards = new ArrayList<>();
    private final FrameLayout stack;
    private final int slop;
    private float scroll, downX, downY, lastY;
    private int mode; // 0 undecided, 1 scrolling, 2 dismissing
    private Card held;
    private VelocityTracker vel;
    private ValueAnimator fling;

    TabSwitcher(BrowserActivity a) {
        super(a);
        this.a = a;
        slop = ViewConfiguration.get(a).getScaledTouchSlop();
        setBackgroundColor(0xFF1B1B1B);
        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundDrawable(Ui.vertical(0xFF3A3A3A, 0xFF262626));
        ImageView kit = new ImageView(a);
        kit.setImageResource(R.drawable.kit_peek);
        kit.setPadding(Ui.dp(a, 8), Ui.dp(a, 6), 0, 0);
        bar.addView(kit, Ui.dp(a, 52), -1);
        Button plus = new Button(a);
        plus.setText("New tab"); plus.setTextColor(Color.WHITE); plus.setBackgroundDrawable(Ui.press(null));
        plus.setCompoundDrawablesWithIntrinsicBounds(new Ic(a, Ic.PLUS, Color.WHITE, 24), null, null, null);
        plus.setOnClickListener(v -> a.newTab(false));
        bar.addView(plus, new LinearLayout.LayoutParams(0, -1, 1));
        Button inc = new Button(a);
        inc.setText("Incognito"); inc.setTextColor(0xFFBBBBBB); inc.setBackgroundDrawable(Ui.press(null));
        inc.setOnClickListener(v -> a.newTab(true));
        bar.addView(inc, new LinearLayout.LayoutParams(0, -1, 1));
        stack = new FrameLayout(a);
        LayoutParams lp = new LayoutParams(-1, -1);
        lp.topMargin = Ui.dp(a, 52);
        addView(stack, lp);
        addView(bar, new LayoutParams(-1, Ui.dp(a, 52)));
        for (Tab t : a.tabs) { Card c = new Card(t); cards.add(c); stack.addView(c); }
        // Open with the current tab comfortably in view.
        post(() -> { scroll = Math.max(0, a.tabs.indexOf(a.current) - 1) * spacing(); clamp(); place(); });
    }
    void invalidateCards() { for (Card c : cards) c.invalidate(); }

    private float spacing() { return Math.max(Ui.dp(a, 90), stack.getHeight() * .30f); }
    private void clamp() { scroll = Math.max(0, Math.min(scroll, Math.max(0, (cards.size() - 2) * spacing()))); }
    private void place() {
        int w = (int) (stack.getWidth() * .86f), h = (int) (stack.getHeight() * .82f);
        for (int i = 0; i < cards.size(); i++) {
            Card c = cards.get(i);
            LayoutParams lp = (LayoutParams) c.getLayoutParams();
            if (lp.width != w || lp.height != h) { lp.width = w; lp.height = h; lp.gravity = Gravity.CENTER_HORIZONTAL; c.setLayoutParams(lp); c.setPivotX(w / 2f); c.setPivotY(0); }
            float y = i * spacing() - scroll;
            // Cards past the top edge pile up with a small visible step instead of scrolling away.
            c.setTranslationY(Ui.dp(a, 14) + (y >= 0 ? y : Math.max(-Ui.dp(a, 10), y * .06f)));
            c.setCameraDistance(Ui.dp(a, 2400));
            c.setRotationX(cards.size() > 1 ? -8 : 0);
            c.setVisibility(y > stack.getHeight() || y < -4 * spacing() ? INVISIBLE : VISIBLE);
        }
    }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); post(() -> { clamp(); place(); }); }
    @Override public boolean onInterceptTouchEvent(MotionEvent e) { return e.getY() > stack.getTop(); }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (fling != null) fling.cancel();
                vel = VelocityTracker.obtain();
                vel.addMovement(e);
                downX = x; downY = lastY = y; mode = 0; held = hit(x, y - stack.getTop());
                return true;
            case MotionEvent.ACTION_MOVE:
                if (vel == null) return true;
                vel.addMovement(e);
                if (mode == 0 && Math.max(Math.abs(x - downX), Math.abs(y - downY)) > slop) mode = held != null && Math.abs(x - downX) > Math.abs(y - downY) ? 2 : 1;
                if (mode == 1) { scroll -= y - lastY; clamp(); place(); }
                if (mode == 2) { held.setTranslationX(x - downX); held.setAlpha(1 - Math.min(.8f, Math.abs(x - downX) / getWidth())); }
                lastY = y;
                return true;
            case MotionEvent.ACTION_UP:
                if (vel == null) return true;
                vel.computeCurrentVelocity(1000);
                float vx = vel.getXVelocity(), vy = vel.getYVelocity();
                vel.recycle(); vel = null; // before acting: selecting a tab removes this view
                if (mode == 0 && held != null) {
                    if (held.onClose(x, y - stack.getTop())) dismiss(held, 1); else a.select(held.tab);
                } else if (mode == 1) fling(-vy);
                else if (mode == 2) {
                    if (Math.abs(x - downX) > getWidth() * .35f || Math.abs(vx) > Ui.dp(a, 600) && vx * (x - downX) > 0) dismiss(held, x > downX ? 1 : -1);
                    else held.animate().translationX(0).alpha(1).setDuration(150);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (held != null) held.animate().translationX(0).alpha(1);
                if (vel != null) { vel.recycle(); vel = null; }
        }
        return true;
    }
    private void fling(float v) {
        fling = ValueAnimator.ofFloat(scroll, scroll + v * .25f);
        fling.setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f));
        fling.setDuration(500);
        fling.addUpdateListener(an -> { scroll = (Float) an.getAnimatedValue(); clamp(); place(); });
        fling.start();
    }
    private Card hit(float x, float y) {
        for (int i = cards.size() - 1; i >= 0; i--) {
            Card c = cards.get(i);
            if (c.getVisibility() == VISIBLE && y >= c.getTranslationY() && y <= c.getTranslationY() + c.getHeight() && x >= c.getLeft() && x <= c.getRight()) return c;
        }
        return null;
    }
    private void dismiss(Card c, int dir) {
        cards.remove(c);
        c.animate().translationX(dir * getWidth()).alpha(0).setDuration(200).setListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator an) { stack.removeView(c); a.closeTab(c.tab); clamp(); place(); }
        });
    }

    private final class Card extends View {
        final Tab tab;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final android.text.TextPaint tp = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        final Ic x = new Ic(a, Ic.STOP, 0xFF777777, 24);
        final int head = Ui.dp(a, 38);
        Card(Tab t) { super(a); tab = t; tp.setTextSize(Ui.dp(a, 15)); setContentDescription(t.label()); }
        boolean onClose(float px, float py) { return px > getRight() - Ui.dp(a, 48) && py < getTranslationY() + head + Ui.dp(a, 6); }
        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight(), r = Ui.dp(a, 4);
            p.setColor(0x66000000);
            c.drawRect(0, 0, w, h, p);
            p.setColor(tab.incognito ? 0xFF3A3F46 : 0xFFEDEDED);
            c.drawRoundRect(new RectF(1, 1, w - 1, h), r, r, p);
            tp.setColor(tab.incognito ? 0xFFEEEEEE : 0xFF333333);
            c.drawText(TextUtils.ellipsize(tab.label(), tp, w - Ui.dp(a, 70), TextUtils.TruncateAt.END).toString(), Ui.dp(a, 14), Ui.dp(a, 25), tp);
            x.setBounds(w - Ui.dp(a, 34), Ui.dp(a, 8), w - Ui.dp(a, 12), Ui.dp(a, 30));
            x.draw(c);
            Rect body = new Rect(Ui.dp(a, 6), head, w - Ui.dp(a, 6), h - Ui.dp(a, 6));
            p.setColor(tab.incognito ? 0xFF26282B : Color.WHITE);
            c.drawRect(body, p);
            if (tab.thumb != null) {
                int sh = Math.min(tab.thumb.getHeight(), tab.thumb.getWidth() * body.height() / Math.max(1, body.width()));
                Rect dst = new Rect(body.left, body.top, body.right, body.top + sh * body.width() / tab.thumb.getWidth());
                c.drawBitmap(tab.thumb, new Rect(0, 0, tab.thumb.getWidth(), sh), dst, p);
            } else {
                android.graphics.drawable.Drawable k = getResources().getDrawable(tab.incognito ? R.drawable.kit_private : R.drawable.kit_sit);
                int s = Ui.dp(a, 120), cx = body.centerX();
                k.setBounds(cx - s / 2, body.top + Ui.dp(a, 30), cx + s / 2, body.top + Ui.dp(a, 30) + s * k.getIntrinsicHeight() / k.getIntrinsicWidth());
                k.draw(c);
            }
        }
    }
}
