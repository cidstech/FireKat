package com.cidstech.firekat.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.preference.PreferenceManager;

/** Typed access to settings; keys match SettingsActivity. */
final class Prefs {
    static final String[] ENGINES = {"DuckDuckGo", "Google", "Bing", "Startpage", "Wikipedia"};
    private static final String[] SEARCH = {"https://duckduckgo.com/?q=", "https://www.google.com/search?q=", "https://www.bing.com/search?q=",
            "https://www.startpage.com/do/search?q=", "https://en.wikipedia.org/w/index.php?search="};
    static final String SUGGEST = "https://duckduckgo.com/ac/?type=list&q=";

    static SharedPreferences sp(Context c) { return PreferenceManager.getDefaultSharedPreferences(c); }
    static boolean on(Context c, String key, boolean def) { return sp(c).getBoolean(key, def); }
    static int num(Context c, String key, int def) {
        try { return Integer.parseInt(sp(c).getString(key, "" + def)); } catch (NumberFormatException e) { return def; }
    }
    static String home(Context c) { return sp(c).getString("home", "").trim(); }

    /** Omnibox rule: looks like an address -> load it, otherwise search. */
    static String toUrl(Context c, String in) {
        String s = in.trim();
        if (s.matches("(?i)^(https?|about|file|data|view-source|resource|moz-extension|javascript):.*")) {
            return s.toLowerCase(java.util.Locale.US).startsWith("javascript:") ? search(c, s) : s;
        }
        boolean host = s.matches("^[^\\s/?#]+\\.[A-Za-z0-9-]{2,}(:\\d+)?([/?#]\\S*)?$") || s.matches("^(localhost|\\[[0-9a-fA-F:]+\\])(:\\d+)?([/?#]\\S*)?$");
        return host ? (s.matches("^(localhost|\\d+\\.|\\[).*") ? "http://" : "https://") + s : search(c, s);
    }
    static String search(Context c, String q) {
        int i = num(c, "search", 0);
        return SEARCH[i >= 0 && i < SEARCH.length ? i : 0] + Uri.encode(q);
    }
}
