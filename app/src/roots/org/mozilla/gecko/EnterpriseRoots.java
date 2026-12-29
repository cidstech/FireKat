/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */
package org.mozilla.gecko;

import android.content.Context;
import android.util.Base64;
import android.util.Log;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.util.ArrayList;
import java.util.Enumeration;
import org.mozilla.gecko.annotation.WrapForJNI;

/**
 * FireKat's replacement for GeckoView's class of the same name. Gecko asks it for extra trust
 * anchors: we supply Mozilla's current CA bundle (updated copy if present, else the bundled one)
 * plus, as upstream does, any CA the user installed on the device.
 */
public class EnterpriseRoots {
    private static final String LOGTAG = "FireKatRoots";

    @WrapForJNI
    private static byte[][] gatherEnterpriseRoots() {
        ArrayList<byte[]> out = new ArrayList<byte[]>();
        Context c = GeckoAppShell.getApplicationContext();
        try {
            File updated = new File(c.getFilesDir(), "cacert.pem");
            InputStream in = updated.exists() ? new FileInputStream(updated) : c.getAssets().open("cacert.pem");
            try { readPem(in, out); } finally { in.close(); }
        } catch (Exception e) {
            Log.e(LOGTAG, "CA bundle", e);
        }
        int bundled = out.size();
        try {
            KeyStore ks = KeyStore.getInstance("AndroidCAStore");
            ks.load(null);
            for (Enumeration<String> it = ks.aliases(); it.hasMoreElements();) {
                String a = it.nextElement();
                if (!a.startsWith("user:")) continue;
                Certificate cert = ks.getCertificate(a);
                if (cert != null) out.add(cert.getEncoded());
            }
        } catch (Exception e) {
            Log.w(LOGTAG, "no user CA store: " + e); // absent before Android 4.0
        }
        Log.i(LOGTAG, bundled + " bundled roots, " + (out.size() - bundled) + " user roots");
        return out.toArray(new byte[0][]);
    }

    private static void readPem(InputStream in, ArrayList<byte[]> out) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "US-ASCII"));
        StringBuilder sb = null;
        for (String l; (l = r.readLine()) != null;) {
            if (l.startsWith("-----BEGIN CERT")) sb = new StringBuilder();
            else if (l.startsWith("-----END CERT") && sb != null) { out.add(Base64.decode(sb.toString(), Base64.DEFAULT)); sb = null; }
            else if (sb != null) sb.append(l);
        }
    }
}
