package org.tgdelta.shim;

import android.util.Log;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.RequestDelegateTimestamp;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tgnet.tl.TL_account;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * TGDELTA: in-process replacement for the MTProto network layer.
 *
 * <p>Every request the Telegram code hands to {@code ConnectionsManager.sendRequest*} lands here
 * first (see the hook at the top of {@code ConnectionsManager.sendRequestInternal}). P2 stage 2
 * answers the startup requests the login screen issues (promo data, languages, app config,
 * auto-download defaults, web-browser settings) with synthesized TL objects; anything else still
 * gets a 500 {@code TGDELTA_SHIM_UNIMPLEMENTED}, so nothing ever reaches the real network.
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
            TLObject response = null;
            TLRPC.TL_error error = null;
            try {
                response = answer(request);
            } catch (Throwable t) {
                log("HANDLER-ERROR #" + requestToken + " " + name + ": " + t);
                FileLog.e(t);
            }
            if (response == null && error == null) {
                error = new TLRPC.TL_error();
                error.code = 500;
                error.text = "TGDELTA_SHIM_UNIMPLEMENTED";
            }
            if (delegate != null) {
                delegate.run(response, error);
            }
            if (delegateTimestamp != null) {
                delegateTimestamp.run(response, error, 0);
            }
            log("RESP #" + requestToken + " " + name + (response != null
                    ? " -> " + response.getClass().getSimpleName()
                    : " -> error " + error.code + " " + error.text));
        });
        return true;
    }

    /** Synthesizes the response for a request, or null when there is no handler yet. */
    private static TLObject answer(TLObject request) {
        if (request instanceof TLRPC.TL_help_getPromoData) {
            final TLRPC.TL_help_promoDataEmpty res = new TLRPC.TL_help_promoDataEmpty();
            // expires=0 means "expired now": MessagesController re-asks every second. Give 24h.
            res.expires = (int) (System.currentTimeMillis() / 1000L) + 24 * 60 * 60;
            return res;
        }
        if (request instanceof TLRPC.TL_help_getNearestDc) {
            final TLRPC.TL_nearestDc res = new TLRPC.TL_nearestDc();
            res.country = "IR";
            res.this_dc = 1;
            res.nearest_dc = 1;
            return res;
        }
        if (request instanceof TLRPC.TL_help_getCountriesList) {
            final TLRPC.TL_help_countriesList res = new TLRPC.TL_help_countriesList();
            res.hash = 0;
            final TLRPC.TL_help_country ir = new TLRPC.TL_help_country();
            ir.flags = 0;
            ir.iso2 = "IR";
            ir.default_name = "Iran";
            final TLRPC.TL_help_countryCode code = new TLRPC.TL_help_countryCode();
            code.flags = 0;
            code.country_code = "98";
            ir.country_codes.add(code);
            res.countries.add(ir);
            return res;
        }
        if (request instanceof TLRPC.TL_langpack_getLanguages) {
            // Empty server language list: the app keeps its built-in languages.
            return new Vector<TLRPC.TL_langPackLanguage>(null);
        }
        if (request instanceof TLRPC.TL_help_getAppConfig) {
            final TLRPC.TL_help_appConfig res = new TLRPC.TL_help_appConfig();
            res.hash = 0;
            res.config = new TLRPC.TL_jsonObject();
            return res;
        }
        if (request instanceof TL_account.getAutoDownloadSettings) {
            final TL_account.autoDownloadSettings res = new TL_account.autoDownloadSettings();
            res.low = autoDownloadPreset(false, 512 * 1024, 5L * 1024 * 1024);
            res.medium = autoDownloadPreset(false, 1024 * 1024, 10L * 1024 * 1024);
            res.high = autoDownloadPreset(false, 2 * 1024 * 1024, 20L * 1024 * 1024);
            return res;
        }
        if (request instanceof TL_account.getWebBrowserSettings) {
            return new TL_account.TL_webBrowserSettingsNotModified();
        }
        return null;
    }

    private static TLRPC.TL_autoDownloadSettings autoDownloadPreset(boolean disabled, int photoMax, long fileMax) {
        final TLRPC.TL_autoDownloadSettings s = new TLRPC.TL_autoDownloadSettings();
        s.flags = 0;
        s.disabled = disabled;
        s.photo_size_max = photoMax;
        s.video_size_max = fileMax;
        s.file_size_max = fileMax;
        s.video_upload_maxbitrate = 40;
        s.small_queue_active_operations_max = 1;
        s.large_queue_active_operations_max = 1;
        return s;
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
