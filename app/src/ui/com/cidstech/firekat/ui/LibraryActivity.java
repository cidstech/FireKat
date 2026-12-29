package com.cidstech.firekat.ui;

import android.app.*;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import com.cidstech.firekat.R;
import java.util.ArrayList;

/** Bookmarks, history and downloads as Holo action bar tabs. */
@SuppressWarnings("deprecation")
public class LibraryActivity extends Activity {
    private static final String[] TABLES = {"bookmarks", "history", "downloads"}, TITLES = {"Bookmarks", "History", "Downloads"};
    private int which;
    private String filter = "";
    private ArrayList<Store.Row> rows = new ArrayList<>();
    private ArrayAdapter<Store.Row> adapter;
    private TextView empty;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        ListView list = new ListView(this);
        adapter = new ArrayAdapter<Store.Row>(this, android.R.layout.simple_list_item_2, android.R.id.text1, rows) {
            @Override public View getView(int i, View v, ViewGroup p) {
                v = super.getView(i, v, p);
                Store.Row r = getItem(i);
                TextView t1 = (TextView) v.findViewById(android.R.id.text1), t2 = (TextView) v.findViewById(android.R.id.text2);
                t1.setText(r.title); t1.setSingleLine();
                t2.setText(which == 0 ? r.url : android.text.format.DateUtils.getRelativeTimeSpanString(r.time) + "  \u00b7  " + (which == 1 ? Ui.host(r.url) : r.url));
                t2.setSingleLine();
                return v;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, i, id) -> open(rows.get(i), false));
        list.setOnItemLongClickListener((p, v, i, id) -> {
            Store.Row r = rows.get(i);
            new AlertDialog.Builder(this).setTitle(r.title).setItems(which == 2 ? new String[] {"Open", "Remove from list"} : new String[] {"Open in new tab", "Remove"}, (d, w) -> {
                if (w == 0) open(r, true); else { Store.get(this).removeId(TABLES[which], r.id); load(); }
            }).show();
            return true;
        });
        empty = new TextView(this);
        empty.setGravity(Gravity.CENTER);
        empty.setTextSize(17);
        empty.setTextColor(0xFF888888);
        android.graphics.drawable.Drawable k = getResources().getDrawable(R.drawable.kit_sit);
        k.setBounds(0, 0, Ui.dp(this, 120), Ui.dp(this, 142));
        empty.setCompoundDrawables(null, k, null, null);
        empty.setPadding(0, Ui.dp(this, 60), 0, 0);
        empty.setText("Nothing here yet");
        col.addView(empty);
        col.addView(list, -1, -1);
        setContentView(col);
        ActionBar bar = getActionBar();
        bar.setTitle("Library");
        bar.setNavigationMode(ActionBar.NAVIGATION_MODE_TABS);
        String start = getIntent().getStringExtra("table");
        for (int i = 0; i < 3; i++) {
            final int n = i;
            bar.addTab(bar.newTab().setText(TITLES[i]).setTabListener(new ActionBar.TabListener() {
                @Override public void onTabSelected(ActionBar.Tab t, FragmentTransaction f) { which = n; load(); invalidateOptionsMenu(); }
                @Override public void onTabUnselected(ActionBar.Tab t, FragmentTransaction f) { }
                @Override public void onTabReselected(ActionBar.Tab t, FragmentTransaction f) { }
            }), TABLES[i].equals(start));
        }
    }
    private void load() {
        rows.clear();
        rows.addAll(Store.get(this).list(TABLES[which], filter, 500));
        adapter.notifyDataSetChanged();
        empty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
    }
    private void open(Store.Row r, boolean newTab) {
        if (which == 2) { startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); return; }
        setResult(RESULT_OK, new Intent().setData(Uri.parse(r.url)).putExtra("new", newTab));
        finish();
    }
    @Override public boolean onCreateOptionsMenu(Menu m) {
        SearchView s = new SearchView(getActionBar().getThemedContext());
        s.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override public boolean onQueryTextSubmit(String q) { return true; }
            @Override public boolean onQueryTextChange(String q) { filter = q; load(); return true; }
        });
        m.add("Search").setIcon(new Ic(this, Ic.SEARCH, 0xFF666666)).setActionView(s).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM | 8);
        m.add(0, 1, 0, "Clear " + TITLES[which].toLowerCase(java.util.Locale.US));
        return true;
    }
    @Override public boolean onOptionsItemSelected(MenuItem i) {
        if (i.getItemId() == 1) new AlertDialog.Builder(this).setMessage(i.getTitle() + "?" + (which == 2 ? " The files themselves are kept." : ""))
                .setPositiveButton("Clear", (d, w) -> { Store.get(this).clear(TABLES[which]); load(); }).setNegativeButton(android.R.string.cancel, null).show();
        return true;
    }
}
