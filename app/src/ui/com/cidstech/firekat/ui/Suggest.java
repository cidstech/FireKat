package com.cidstech.firekat.ui;

import android.net.Uri;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.ArrayList;
import org.json.JSONArray;
import org.mozilla.geckoview.*;

/** Omnibox suggestions: bookmarks, then history, then the search service (never from incognito tabs). */
final class Suggest extends BaseAdapter implements Filterable {
    private final BrowserActivity a;
    private ArrayList<Store.Row> rows = new ArrayList<>();
    private String latest = "";
    Suggest(BrowserActivity a) { this.a = a; }
    @Override public int getCount() { return rows.size(); }
    @Override public Store.Row getItem(int i) { return rows.get(i); }
    @Override public long getItemId(int i) { return i; }
    @Override public View getView(int i, View v, ViewGroup p) {
        TextView t = v != null ? (TextView) v : new TextView(a);
        Store.Row r = rows.get(i);
        SpannableStringBuilder s = new SpannableStringBuilder(r.title);
        if (r.id >= 0 && !r.title.equals(r.url)) {
            int n = s.length();
            s.append("\n").append(r.url);
            s.setSpan(new android.text.style.ForegroundColorSpan(0xFF669900), n, s.length(), 0);
            s.setSpan(new android.text.style.RelativeSizeSpan(.8f), n, s.length(), 0);
        }
        t.setText(s);
        t.setMaxLines(2);
        t.setTextSize(16);
        t.setTextColor(0xFF333333);
        t.setBackgroundColor(0xFFFAFAFA);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(Ui.dp(a, 48));
        t.setPadding(Ui.dp(a, 10), Ui.dp(a, 4), Ui.dp(a, 10), Ui.dp(a, 4));
        t.setCompoundDrawablePadding(Ui.dp(a, 10));
        t.setCompoundDrawablesWithIntrinsicBounds(new Ic(a, r.id >= 0 ? Ic.GLOBE : Ic.SEARCH, 0xFF999999, 20), null, null, null);
        return t;
    }
    @Override public Filter getFilter() {
        return new Filter() {
            @Override protected FilterResults performFiltering(CharSequence q) {
                FilterResults f = new FilterResults();
                ArrayList<Store.Row> out = new ArrayList<>();
                String s = q == null ? "" : q.toString().trim();
                if (s.length() > 0) {
                    out.addAll(Store.get(a).list("bookmarks", s, 2));
                    for (Store.Row h : Store.get(a).list("history", s, 5)) { boolean dup = false; for (Store.Row o : out) dup |= o.url.equals(h.url); if (!dup) out.add(h); }
                }
                f.values = out; f.count = out.size();
                return f;
            }
            @Override @SuppressWarnings("unchecked") protected void publishResults(CharSequence q, FilterResults f) {
                rows = f.values == null ? new ArrayList<>() : (ArrayList<Store.Row>) f.values;
                notifyDataSetChanged();
                latest = q == null ? "" : q.toString().trim();
                if (latest.length() > 1 && !a.current.incognito && Prefs.on(a, "suggest", true) && !latest.contains("://")) online(latest);
            }
            @Override public CharSequence convertResultToString(Object o) { return ((Store.Row) o).url; }
        };
    }
    private void online(String q) {
        new GeckoWebExecutor(Gecko.runtime).fetch(new WebRequest.Builder(Prefs.SUGGEST + Uri.encode(q)).build(), GeckoWebExecutor.FETCH_FLAGS_ANONYMOUS).accept(r -> {
            if (r == null || r.body == null) return;
            new Thread("suggest") {
                @Override public void run() {
                    final ArrayList<Store.Row> more = new ArrayList<>();
                    try {
                        ByteArrayOutputStream o = new ByteArrayOutputStream();
                        byte[] b = new byte[4096];
                        for (int n; (n = r.body.read(b)) > 0 && o.size() < 65536;) o.write(b, 0, n);
                        JSONArray arr = new JSONArray(o.toString("UTF-8")).getJSONArray(1);
                        for (int i = 0; i < Math.min(5, arr.length()); i++) more.add(new Store.Row(-1, Prefs.search(a, arr.getString(i)), arr.getString(i), 0));
                    } catch (Exception e) { return; } finally { Downloads.close(r.body); }
                    a.runOnUiThread(() -> { if (q.equals(latest)) { rows = new ArrayList<>(rows); rows.addAll(more); notifyDataSetChanged(); } });
                }
            }.start();
        }, e -> { });
    }
}
