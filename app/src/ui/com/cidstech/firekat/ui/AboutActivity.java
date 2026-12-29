package com.cidstech.firekat.ui;

import android.app.Activity;
import android.graphics.Color;
import android.os.*;
import android.text.Html;
import android.text.method.LinkMovementMethod;
import android.view.*;
import android.widget.*;
import com.cidstech.firekat.R;
import com.cidstech.firekat.boot.App;

/** Credits and versions. Tap Kit a few times for a KitKat-style surprise. */
@SuppressWarnings("deprecation")
public class AboutActivity extends Activity {
    private int taps;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("About FireKat");
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = Ui.dp(this, 24);
        col.setPadding(p, p, p, p);
        ImageView kit = new ImageView(this);
        kit.setImageResource(R.drawable.kit_heart);
        col.addView(kit, Ui.dp(this, 200), Ui.dp(this, 200));
        String v = "?";
        try { v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
        TextView t = new TextView(this);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(16);
        t.setLineSpacing(0, 1.15f);
        t.setMovementMethod(LinkMovementMethod.getInstance());
        t.setText(Html.fromHtml("<big><b>FireKat " + v + "</b></big><br>A modern browser for the Androids everyone else forgot"
                + "<br><br><b>Made by</b><br>Cidstech<br>Claude Opus 5.6"
                + "<br><br><b>Running</b><br>Gecko " + App.engine().geckoVersion + " (" + App.engine().abi + ")<br>uBlock Origin " + ubo() + "<br>Android " + Build.VERSION.RELEASE + " on " + android.text.TextUtils.htmlEncode(Build.MODEL)
                + "<br><br><b>Thanks to</b><br>Mozilla, for Gecko and for Kit (<a href='https://www.mozilla.org/MPL/2.0/'>MPL 2.0</a>)<br>Raymond Hill, for <a href='https://github.com/gorhill/uBlock'>uBlock Origin</a> (GPL 3.0)<br>Basket5125, for <a href='https://github.com/Basket5125/Gecko-Browser/tree/v1.0-beta.3/engine'>Gecko 162 on Android 4.1 to 7</a> (MPL 2.0)<br>The XZ for Java and curl projects"
                + "<br><br><small>FireKat is an independent project. It is not made, endorsed or supported by Mozilla. Firefox is a trademark of the Mozilla Foundation.</small>"));
        col.addView(t);
        ScrollView s = new ScrollView(this);
        s.addView(col);
        setContentView(s);
        kit.setOnClickListener(x -> { if (++taps == 5) egg(); });
    }
    private String ubo() { org.mozilla.geckoview.WebExtension e = Gecko.extensions.get(Gecko.UBO); return e == null ? "not running" : e.metaData.version; }

    private void egg() {
        taps = 0;
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(0xFFB3150F);
        ImageView k = new ImageView(this);
        k.setImageResource(R.drawable.kit_peek);
        f.addView(k, new FrameLayout.LayoutParams(Ui.dp(this, 260), Ui.dp(this, 300), Gravity.CENTER));
        TextView t = new TextView(this);
        t.setText("Kit, unwrapped");
        t.setTextColor(Color.WHITE); t.setTextSize(20); t.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lp.bottomMargin = Ui.dp(this, 48);
        f.addView(t, lp);
        getActionBar().hide();
        setContentView(f);
        k.setScaleX(0); k.setScaleY(0);
        k.animate().scaleX(1).scaleY(1).rotation(720).setDuration(900);
        k.setOnClickListener(v -> v.animate().rotationBy(360).setDuration(600));
    }
}
