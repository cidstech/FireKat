package com.cidstech.firekat.ui;

import android.graphics.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import com.cidstech.firekat.R;
import java.util.*;

/** New tab page: Kit up top, a grid of sites, and the three section tabs along the bottom. */
@SuppressWarnings("deprecation")
final class NtpView extends LinearLayout {
    private static final String[] NAMES = {"Most visited", "Bookmarks", "Recently closed"};
    private static int section;
    private final BrowserActivity a;
    private final FrameLayout body;
    private final TextView[] tabs = new TextView[3];
    private final boolean night;

    NtpView(BrowserActivity a, boolean incognito) {
        super(a);
        this.a = a;
        night = Prefs.on(a, "night", false);
        setOrientation(VERTICAL);
        setBackgroundColor(incognito ? 0xFF2B2E33 : night ? 0xFF1B1B1B : 0xFFF0F0F0);
        setClickable(true);
        body = new FrameLayout(a);
        if (incognito) {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(VERTICAL);
            col.setGravity(Gravity.CENTER);
            col.setPadding(Ui.dp(a, 28), Ui.dp(a, 16), Ui.dp(a, 28), Ui.dp(a, 16));
            ImageView k = new ImageView(a);
            k.setImageResource(R.drawable.kit_private);
            col.addView(k, Ui.dp(a, 150), Ui.dp(a, 170));
            TextView t = new TextView(a);
            t.setText(Html.fromHtml("<big>You've gone incognito</big><br><br>Kit forgets the pages, cookies and searches from these tabs once you close them. Files you download and bookmarks you add are kept.<br><br>This doesn't hide you from websites, your employer or your internet provider."));
            t.setTextColor(0xFFCCCCCC); t.setTextSize(16); t.setGravity(Gravity.CENTER); t.setPadding(0, Ui.dp(a, 16), 0, 0);
            col.addView(t);
            ScrollView s = new ScrollView(a);
            s.setFillViewport(true);
            s.addView(col);
            addView(s, -1, -1);
            return;
        }
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER);
        ImageView k = new ImageView(a);
        k.setImageResource(R.drawable.kit_sit);
        head.addView(k, Ui.dp(a, 80), Ui.dp(a, 92));
        TextView name = new TextView(a);
        SpannableString s = new SpannableString("FireKat");
        s.setSpan(new android.text.style.ForegroundColorSpan(0xFFE8590C), 0, 4, 0);
        s.setSpan(new android.text.style.ForegroundColorSpan(night ? 0xFFB98563 : 0xFF6B3A26), 4, 7, 0);
        name.setText(s);
        name.setTextSize(36);
        name.setTypeface(Typeface.create("sans-serif-light", 0));
        head.addView(name);
        head.setPadding(0, Ui.dp(a, 10), Ui.dp(a, 14), Ui.dp(a, 6));
        addView(head);
        addView(body, new LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(a);
        bar.setBackgroundDrawable(night ? Ui.vertical(0xFF333333, 0xFF262626) : Ui.vertical(0xFFE4E4E4, 0xFFD2D2D2));
        for (int i = 0; i < 3; i++) {
            final int n = i;
            TextView t = tabs[i] = new TextView(a);
            t.setText(NAMES[i]); t.setGravity(Gravity.CENTER); t.setTextSize(14); t.setSingleLine();
            t.setOnClickListener(v -> { section = n; refresh(); });
            bar.addView(t, new LayoutParams(0, Ui.dp(a, 48), 1));
        }
        addView(bar);
        refresh();
    }

    void refresh() {
        if (tabs[0] == null) return;
        for (int i = 0; i < 3; i++) {
            boolean on = i == section;
            tabs[i].setTextColor(on ? 0xFF0099CC : night ? 0xFFAAAAAA : 0xFF666666);
            android.graphics.drawable.LayerDrawable l = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[] {new android.graphics.drawable.ColorDrawable(on ? Ui.BLUE : 0)});
            final int h = Ui.dp(a, 48);
            l.setLayerInset(0, 0, h - Ui.dp(a, 4), 0, 0);
            tabs[i].setBackgroundDrawable(l);
        }
        body.removeAllViews();
        ArrayList<Store.Row> rows = new ArrayList<>();
        final List<Tab> closed = a.recentlyClosed();
        if (section == 0) rows = Store.get(a).top(12);
        else if (section == 1) rows = Store.get(a).list("bookmarks", "", 60);
        else for (Tab t : closed) rows.add(new Store.Row(0, t.url, t.title, 0));
        if (rows.isEmpty()) {
            TextView t = new TextView(a);
            t.setText(section == 0 ? "Sites you visit will show up here" : section == 1 ? "Tap the star to keep a page here" : "No recently closed tabs");
            t.setTextColor(0xFF999999); t.setTextSize(16); t.setGravity(Gravity.CENTER);
            body.addView(t, -1, -1);
            return;
        }
        final ArrayList<Store.Row> r = rows;
        GridView g = new GridView(a);
        g.setNumColumns(GridView.AUTO_FIT);
        g.setColumnWidth(Ui.dp(a, 100));
        g.setVerticalSpacing(Ui.dp(a, 12)); g.setHorizontalSpacing(Ui.dp(a, 12));
        g.setPadding(Ui.dp(a, 14), Ui.dp(a, 8), Ui.dp(a, 14), Ui.dp(a, 14));
        g.setClipToPadding(false);
        g.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return r.size(); }
            @Override public Object getItem(int i) { return r.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View v, ViewGroup p) { return tile(r.get(i)); }
        });
        g.setOnItemClickListener((p, v, i, id) -> { if (section == 2) a.reopen(closed.get(i)); else a.go(r.get(i).url); });
        g.setOnItemLongClickListener((p, v, i, id) -> {
            if (section == 2) return false;
            new android.app.AlertDialog.Builder(a).setTitle(r.get(i).title).setItems(new String[] {"Open in new tab", "Remove"}, (d, w) -> {
                if (w == 0) a.openTab(r.get(i).url, false, true); else { Store.get(a).remove(section == 0 ? "history" : "bookmarks", r.get(i).url); refresh(); }
            }).show();
            return true;
        });
        body.addView(g, -1, -1);
    }

    /** A card with the site's initial on a colour derived from its host, so sites stay recognisable offline. */
    private View tile(Store.Row row) {
        String host = Ui.host(row.url);
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(VERTICAL);
        c.setBackgroundDrawable(Ui.box(night ? 0xFF2C2C2C : Color.WHITE, night ? 0xFF444444 : 0xFFCCCCCC, 0, Math.max(1, Ui.dp(a, 1))));
        TextView big = new TextView(a);
        big.setText(host.length() == 0 ? "?" : host.substring(0, 1).toUpperCase(Locale.getDefault()));
        big.setTextColor(Color.WHITE); big.setTextSize(30); big.setGravity(Gravity.CENTER);
        int[] holo = {0xFF33B5E5, 0xFFAA66CC, 0xFF99CC00, 0xFFFFBB33, 0xFFFF4444, 0xFF0099CC, 0xFF669900, 0xFFE8590C, 0xFF6B3A26};
        big.setBackgroundColor(holo[(host.hashCode() & 0x7fffffff) % holo.length]);
        LayoutParams lp = new LayoutParams(-1, Ui.dp(a, 60));
        lp.setMargins(Ui.dp(a, 3), Ui.dp(a, 3), Ui.dp(a, 3), 0);
        c.addView(big, lp);
        TextView t = new TextView(a);
        t.setText(row.title); t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END);
        t.setTextSize(12); t.setTextColor(night ? 0xFFCCCCCC : 0xFF555555);
        t.setPadding(Ui.dp(a, 6), Ui.dp(a, 5), Ui.dp(a, 6), Ui.dp(a, 6));
        c.addView(t);
        return c;
    }
}
