package com.cidstech.firekat.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Placeholder. The real BrowserActivity ships inside the engine and shadows this one once grafted;
 * this runs only if Android restores the task before an updated engine has been unpacked.
 */
public class BrowserActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(null);
        startActivity(new Intent().setClassName(this, "com.cidstech.firekat.boot.SetupActivity"));
        finish();
    }
}
