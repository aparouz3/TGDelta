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

    /** Human-readable log the owner can share from the phone (precursor of the P2 shim log). */
    public static void logToFile(Context context, String line) {
        try {
            File dir = context.getExternalFilesDir(null);
            if (dir == null) {
                dir = context.getFilesDir();
            }
            final File f = new File(dir, "tgdelta-core.log");
            try (java.io.FileWriter w = new java.io.FileWriter(f, true)) {
                w.write(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(new java.util.Date())
                        + " " + line + "\n");
            }
        } catch (Throwable ignore) {
        }
    }

    public static synchronized void init(Context context) {
        if (accounts != null) {
            return;
        }
        try {
            System.loadLibrary("native-utils");
            final File deltaDir = new File(context.getFilesDir(), "delta");
            if (!deltaDir.exists() && !deltaDir.mkdirs()) {
                logToFile(context, "core: cannot create " + deltaDir);
                Log.e(TAG, "core: cannot create " + deltaDir);
                return;
            }
            accounts = new DcAccounts(deltaDir.getAbsolutePath(), new DcEventChannel());
            final int[] ids = accounts.getAll();
            final String line = "core: libnative-utils loaded, dir=" + deltaDir + ", accounts=" + (ids == null ? -1 : ids.length);
            logToFile(context, line);
            Log.i(TAG, line);
        } catch (Throwable t) {
            logToFile(context, "core: init failed: " + t);
            Log.e(TAG, "core: init failed", t);
        }
    }

    public static synchronized DcAccounts getAccounts() {
        return accounts;
    }
}
