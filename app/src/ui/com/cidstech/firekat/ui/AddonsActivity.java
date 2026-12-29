package com.cidstech.firekat.ui;

import android.app.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import com.cidstech.firekat.R;
import java.util.ArrayList;
import org.mozilla.geckoview.*;

/** Installed add-ons, plus installing from addons.mozilla.org. */
public class AddonsActivity extends Activity {
    static AddonsActivity visible;
    private final ArrayList<WebExtension> items = new ArrayList<>();
    private BaseAdapter adapter;
    private static final String[][] PICKS = {{"Dark Reader", "darkreader"}, {"Privacy Badger", "privacy-badger17"}, {"SponsorBlock", "sponsorblock"}, {"Decentraleyes", "decentraleyes"}, {"Violentmonkey", "violentmonkey"}};

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Add-ons");
        ListView l = new ListView(this);
        adapter = new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public Object getItem(int i) { return items.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View v, ViewGroup p) {
                if (v == null) v = getLayoutInflater().inflate(android.R.layout.simple_list_item_2, p, false);
                WebExtension e = items.get(i);
                ((TextView) v.findViewById(android.R.id.text1)).setText((e.metaData.name == null ? e.id : e.metaData.name) + "  " + e.metaData.version);
                ((TextView) v.findViewById(android.R.id.text2)).setText((e.metaData.enabled ? "On" : "Off") + (e.isBuiltIn ? "  \u00b7  Built into FireKat" : "") + (e.metaData.description == null ? "" : "\n" + e.metaData.description));
                return v;
            }
        };
        TextView foot = new TextView(this);
        foot.setText(Gecko.uboError == null ? "Use the menu to add more. Not every Firefox add-on supports Android." : "uBlock Origin could not start: " + Gecko.uboError);
        foot.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));
        l.addFooterView(foot, null, false);
        l.setAdapter(adapter);
        l.setOnItemClickListener((p, v, i, id) -> { if (i < items.size()) manage(items.get(i)); });
        setContentView(l);
    }
    @Override protected void onResume() { super.onResume(); visible = this; reload(); }
    @Override protected void onPause() { super.onPause(); visible = null; }
    private void reload() { if (Gecko.runtime != null) Gecko.refreshExtensions(() -> { items.clear(); items.addAll(Gecko.extensions.values()); adapter.notifyDataSetChanged(); }); }

    private void manage(WebExtension e) {
        WebExtensionController c = Gecko.runtime.getWebExtensionController();
        ArrayList<String> n = new ArrayList<>();
        ArrayList<Runnable> a = new ArrayList<>();
        if (e.metaData.enabled && e.metaData.optionsPageUrl != null) { n.add("Options"); a.add(() -> { if (Gecko.window != null) { Gecko.window.openTab(e.metaData.optionsPageUrl, false, true); finish(); } }); }
        n.add(e.metaData.enabled ? "Turn off" : "Turn on");
        a.add(() -> done(e.metaData.enabled ? c.disable(e, WebExtensionController.EnableSource.USER) : c.enable(e, WebExtensionController.EnableSource.USER)));
        n.add(e.metaData.allowedInPrivateBrowsing ? "Don't run in incognito" : "Run in incognito");
        a.add(() -> done(c.setAllowedInPrivateBrowsing(e, !e.metaData.allowedInPrivateBrowsing)));
        if (!e.isBuiltIn) { n.add("Check for update"); a.add(() -> done(c.update(e))); n.add("Remove"); a.add(() -> done(c.uninstall(e))); }
        new AlertDialog.Builder(this).setTitle(e.metaData.name).setItems(n.toArray(new String[0]), (d, i) -> a.get(i).run()).show();
    }
    private void done(GeckoResult<?> r) { r.accept(v -> reload(), e -> { Ui.toast(this, "That didn't work: " + e.getMessage()); reload(); }); }

    @Override public boolean onCreateOptionsMenu(Menu m) {
        m.add(0, 1, 0, "Add").setIcon(new Ic(this, Ic.PLUS, 0xFF666666)).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }
    @Override public boolean onOptionsItemSelected(MenuItem i) {
        String[] n = new String[PICKS.length + 1];
        for (int k = 0; k < PICKS.length; k++) n[k] = PICKS[k][0];
        n[PICKS.length] = "By name or address\u2026";
        new AlertDialog.Builder(this).setTitle("Add from addons.mozilla.org").setItems(n, (d, k) -> { if (k < PICKS.length) install(PICKS[k][1]); else ask(); }).show();
        return true;
    }
    private void ask() {
        EditText e = new EditText(this);
        e.setHint("e.g. darkreader, or an addons.mozilla.org link");
        e.setSingleLine();
        new AlertDialog.Builder(this).setTitle("Add-on").setView(e).setPositiveButton("Add", (d, w) -> {
            String s = e.getText().toString().trim();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("addon/([^/?#]+)").matcher(s);
            if (m.find()) s = m.group(1);
            if (s.length() > 0) install(s);
        }).setNegativeButton(android.R.string.cancel, null).show();
    }
    private void install(String slug) {
        Ui.toast(this, "Fetching " + slug + "\u2026");
        String url = "https://addons.mozilla.org/android/downloads/latest/" + android.net.Uri.encode(slug) + "/latest.xpi";
        Gecko.runtime.getWebExtensionController().install(url).accept(e -> { Gecko.adopt(e); Ui.toast(this, "Added " + e.metaData.name); reload(); }, e -> Ui.toast(this, "Couldn't add it (" + e.getMessage() + ")"));
    }
}
