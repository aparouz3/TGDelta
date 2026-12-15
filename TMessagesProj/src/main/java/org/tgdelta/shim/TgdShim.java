package org.tgdelta.shim;

import android.util.Log;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.RequestDelegateTimestamp;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * TGDELTA: in-process replacement for the MTProto network layer.
 *
 * <p>Every request the Telegram code hands to {@code ConnectionsManager.sendRequest*} lands here
 * first (see the hook at the top of {@code ConnectionsManager.sendRequestInternal}). P2 stage 1
 * only records what the app asks for and answers every request with an error, so nothing reaches
 * the real network. Later stages answer from the Delta Chat core.
 */
public final class TgdShim {
    private static final String TAG = "TgdShim";
    private static final String LOG_NAME = "tgdelta-shim.log";
    private static final long LOG_MAX_BYTES = 1_000_000L;

    /** Master switch; flipping this to false restores the real network path. */
    public static final boolean ENABLED = true;

    private TgdShim() {}

    public static boolean handle(TLObject request, RequestDelegate delegate,
                                 RequestDelegateTimestamp delegateTimestamp, int requestToken) {
        if (!ENABLED || request == null) {
            return false;
        }
        final String name = request.getClass().getSimpleName();
        log("REQ #" + requestToken + " " + name);
        Utilities.globalQueue.postRunnable(() -> {
            final TLRPC.TL_error error = new TLRPC.TL_error();
            error.code = 500;
            error.text = "TGDELTA_SHIM_UNIMPLEMENTED";
            if (delegate != null) {
                delegate.run(null, error);
            }
            if (delegateTimestamp != null) {
                delegateTimestamp.run(null, error, 0);
            }
            log("RESP #" + requestToken + " " + name + " -> 500 (no handler yet)");
        });
        return true;
    }

    /** Appends one line to tgdelta-shim.log in the app's external files dir (readable without adb). */
    public static void log(String line) {
        Log.i(TAG, line);
        FileLog.d("tgdelta-shim: " + line);
        try {
            File dir = ApplicationLoader.applicationContext.getExternalFilesDir(null);
            if (dir == null) {
                dir = ApplicationLoader.applicationContext.getFilesDir();
            }
            final File file = new File(dir, LOG_NAME);
            if (file.length() > LOG_MAX_BYTES) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
            try (FileWriter writer = new FileWriter(file, true)) {
                writer.write(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())
                        + " " + line + "\n");
            }
        } catch (Throwable ignore) {
        }
    }
}
