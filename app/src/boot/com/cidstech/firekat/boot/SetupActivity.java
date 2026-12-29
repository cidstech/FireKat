package com.cidstech.firekat.boot;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import com.cidstech.firekat.R;

/** Launcher entry point. Unpacks the engine on first run, then hands every intent to the browser. */
public class SetupActivity extends Activity {
    private static Thread sWorker;
    private static volatile int sPermille;
    private static volatile String sError;
    private ProgressBar mBar;
    private TextView mText;
    private Button mRetry;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (((App) getApplication()).graft()) { launch(); return; }
        float d = getResources().getDisplayMetrics().density;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setBackgroundColor(0xFFF0F0F0);
        int pad = (int) (32 * d);
        col.setPadding(pad, pad, pad, pad);
        ImageView kit = new ImageView(this);
        kit.setImageResource(R.drawable.kit_meditate);
        col.addView(kit, new LinearLayout.LayoutParams((int) (180 * d), (int) (180 * d)));
        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextSize(30);
        title.setTextColor(0xFF333333);
        title.setGravity(Gravity.CENTER);
        col.addView(title);
        mText = new TextView(this);
        mText.setTextSize(15);
        mText.setTextColor(0xFF666666);
        mText.setGravity(Gravity.CENTER);
        mText.setPadding(0, pad / 2, 0, pad / 2);
        col.addView(mText);
        mBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        mBar.setMax(1000);
        col.addView(mBar, new LinearLayout.LayoutParams((int) (260 * d), -2));
        mRetry = new Button(this);
        mRetry.setText(R.string.retry);
        mRetry.setVisibility(View.GONE);
        mRetry.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sError = null; start(); }
        });
        col.addView(mRetry);
        setContentView(col);
        start();
    }

    private void start() {
        final Engine e = App.engine();
        if (e == null) {
            mBar.setVisibility(View.GONE);
            mText.setText(getString(R.string.no_engine, Build.VERSION.RELEASE, Build.CPU_ABI));
            return;
        }
        mRetry.setVisibility(View.GONE);
        if (sWorker == null) {
            final App app = (App) getApplication();
            sWorker = new Thread("engine-install") {
                @Override public void run() {
                    try {
                        e.install(app, new Engine.Progress() {
                            @Override public void onProgress(long done, long total) { sPermille = (int) (done * 1000 / Math.max(1, total)); }
                        });
                    } catch (Throwable t) {
                        sError = String.valueOf(t.getMessage());
                    }
                    sWorker = null;
                }
            };
            sWorker.start();
        }
        poll();
    }

    private void poll() {
        if (isFinishing()) return;
        mBar.setProgress(sPermille);
        if (sError != null) {
            mText.setText(sError);
            mRetry.setVisibility(View.VISIBLE);
            return;
        }
        if (sWorker == null && App.engine().isReady()) {
            mText.setText(R.string.optimizing);
            mBar.setIndeterminate(true);
            // First dex optimisation can take a while on Dalvik; keep the UI drawing meanwhile.
            new Thread("graft") {
                @Override public void run() {
                    final boolean ok = ((App) getApplication()).graft();
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (ok) launch(); else mText.setText(R.string.graft_failed);
                        }
                    });
                }
            }.start();
            return;
        }
        mText.setText(getString(R.string.unwrapping, App.engine().geckoVersion, sPermille / 10));
        mBar.postDelayed(new Runnable() { @Override public void run() { poll(); } }, 100);
    }

    private void launch() {
        Intent in = getIntent();
        Intent out = new Intent(Intent.ACTION_VIEW.equals(in.getAction()) || Intent.ACTION_WEB_SEARCH.equals(in.getAction())
                || Intent.ACTION_SEND.equals(in.getAction()) ? in.getAction() : Intent.ACTION_MAIN);
        out.setClassName(this, "com.cidstech.firekat.ui.BrowserActivity");
        out.setData(in.getData());
        if (in.getExtras() != null) out.putExtras(in.getExtras());
        startActivity(out);
        finish();
    }
}
