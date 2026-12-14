package org.tgdelta.core;

import android.content.Context;
import android.util.Log;

import com.b44t.messenger.DcAccounts;
import com.b44t.messenger.DcEventChannel;

import java.io.File;

/**
 * TGDELTA: in-process Delta Chat core. P1 only proves the native core loads
 * inside the Telegram app and can create its account directory; the shim that
 * answers Telegram's TL requests is P2.
 */
public final class TgdDeltaCore {
    private static final String TAG = "TGDELTA";

    private static DcAccounts accounts;

    private TgdDeltaCore() {}

    public static synchronized void init(Context context) {
        if (accounts != null) {
            return;
        }
        try {
            System.loadLibrary("native-utils");
            final File deltaDir = new File(context.getFilesDir(), "delta");
            if (!deltaDir.exists() && !deltaDir.mkdirs()) {
                Log.e(TAG, "core: cannot create " + deltaDir);
                return;
            }
            accounts = new DcAccounts(deltaDir.getAbsolutePath(), new DcEventChannel());
            final int[] ids = accounts.getAll();
            Log.i(TAG, "core: libnative-utils loaded, accounts dir=" + deltaDir + ", accounts=" + (ids == null ? -1 : ids.length));
        } catch (Throwable t) {
            Log.e(TAG, "core: init failed", t);
        }
    }

    public static synchronized DcAccounts getAccounts() {
        return accounts;
    }
}
