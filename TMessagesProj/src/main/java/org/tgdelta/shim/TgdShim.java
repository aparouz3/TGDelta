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
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

import android.text.TextUtils;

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
            } catch (ShimError e) {
                log("HANDLER-ERROR #" + requestToken + " " + name + ": " + e.error.code + " " + e.error.text);
                error = e.error;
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

        // ---- P3.1: fake login flow (config lives in ShimConfig) ----
        if (request instanceof TLRPC.TL_auth_sendCode) {
            final TLRPC.TL_auth_sentCode res = new TLRPC.TL_auth_sentCode();
            res.flags = 0;
            res.type = new TLRPC.TL_auth_sentCodeTypeSms();
            res.type.length = ShimConfig.FAKE_CODE.length();
            res.phone_code_hash = ShimConfig.FAKE_PHONE_HASH;
            res.timeout = 60;
            log("AUTH sendCode -> fixed code");
            return res;
        }
        if (request instanceof TLRPC.TL_auth_signIn) {
            final TLRPC.TL_auth_signIn req = (TLRPC.TL_auth_signIn) request;
            if (!TextUtils.equals(ShimConfig.FAKE_CODE, req.phone_code)) {
                throw new ShimError(400, "PHONE_CODE_INVALID");
            }
            log("AUTH signIn -> fixed user " + ShimConfig.FAKE_USER_ID);
            // P4 hook: single place where the Delta Chat account gets created.
            org.tgdelta.core.DcBackend.ensureAccount();
            return authAuthorization();
        }
        if (request instanceof TLRPC.TL_auth_exportAuthorization) {
            final TLRPC.TL_auth_exportedAuthorization res = new TLRPC.TL_auth_exportedAuthorization();
            res.id = ShimConfig.FAKE_USER_ID;
            res.bytes = "tgdelta-p3".getBytes(StandardCharsets.UTF_8);
            return res;
        }
        if (request instanceof TLRPC.TL_auth_importAuthorization) {
            return authAuthorization();
        }
        if (request instanceof TLRPC.TL_auth_logOut) {
            return new TLRPC.TL_auth_loggedOut();
        }

        // ---- P3.2: empty Telegram shell after fake login ----
        if (request instanceof TLRPC.TL_help_getConfig) {
            return shimConfig();
        }
        if (request instanceof TLRPC.TL_updates_getState) {
            return updatesState();
        }
        if (request instanceof TLRPC.TL_users_getUsers) {
            final TLRPC.TL_users_getUsers req = (TLRPC.TL_users_getUsers) request;
            final ArrayList<TLRPC.User> out = new ArrayList<>();
            if (req.id != null) {
                for (TLRPC.InputUser u : req.id) {
                    if (u != null && u.user_id == ShimConfig.FAKE_USER_ID) {
                        out.add(fakeUser());
                    }
                }
            }
            final Vector<TLRPC.User> res = new Vector<>(TLRPC.User::TLdeserialize);
            res.objects.addAll(out);
            return res;
        }
        if (request instanceof TLRPC.TL_users_getFullUser) {
            final TLRPC.TL_users_userFull res = new TLRPC.TL_users_userFull();
            final TLRPC.TL_userFull full = new TLRPC.TL_userFull();
            full.flags = 0;
            full.id = ShimConfig.FAKE_USER_ID;
            full.about = "";
            full.settings = new TLRPC.TL_peerSettings();
            full.notify_settings = new TLRPC.TL_peerNotifySettings();
            full.common_chats_count = 0;
            full.user = fakeUser();
            res.full_user = full;
            res.users.add(fakeUser());
            return res;
        }
        if (request instanceof TLRPC.TL_contacts_getContacts) {
            return new TLRPC.TL_contacts_contacts();
        }
        if (request instanceof TLRPC.TL_messages_getDialogs) {
            return new TLRPC.TL_messages_dialogs();
        }
        if (request instanceof TLRPC.TL_messages_getPeerDialogs) {
            final TLRPC.TL_messages_peerDialogs res = new TLRPC.TL_messages_peerDialogs();
            res.state = updatesState();
            return res;
        }
        if (request instanceof TL_account.getNotifySettings) {
            final TLRPC.TL_peerNotifySettings res = new TLRPC.TL_peerNotifySettings();
            res.flags = 0;
            res.show_previews = true;
            res.silent = false;
            res.mute_until = 0;
            return res;
        }
        if (request instanceof TL_account.updateNotifySettings
                || request instanceof TL_account.updateStatus
                || request instanceof TL_account.registerDevice
                || request instanceof TL_account.unregisterDevice) {
            return new TLRPC.TL_boolTrue();
        }
        return null;
    }

    private static final class ShimError extends RuntimeException {
        final TLRPC.TL_error error;

        ShimError(int code, String text) {
            error = new TLRPC.TL_error();
            error.code = code;
            error.text = text;
        }
    }

    private static TLRPC.TL_auth_authorization authAuthorization() {
        final TLRPC.TL_auth_authorization res = new TLRPC.TL_auth_authorization();
        res.flags = 0;
        res.user = fakeUser();
        return res;
    }

    private static TLRPC.TL_user FAKE_USER_CACHE;

    private static synchronized TLRPC.TL_user fakeUser() {
        if (FAKE_USER_CACHE == null) {
            final TLRPC.TL_user u = new TLRPC.TL_user();
            u.flags = 0;
            u.self = true;
            u.contact = false;
            u.mutual_contact = false;
            u.deleted = false;
            u.bot = false;
            u.restricted = false;
            u.min = false;
            u.id = ShimConfig.FAKE_USER_ID;
            u.access_hash = ShimConfig.FAKE_ACCESS_HASH;
            u.first_name = ShimConfig.FAKE_FIRST_NAME;
            u.last_name = ShimConfig.FAKE_LAST_NAME;
            u.phone = ShimConfig.FAKE_PHONE;
            u.lang_code = "en";
            u.status = new TLRPC.TL_userStatusEmpty();
            FAKE_USER_CACHE = u;
        }
        return FAKE_USER_CACHE;
    }

    private static TLRPC.TL_updates_state updatesState() {
        final TLRPC.TL_updates_state res = new TLRPC.TL_updates_state();
        res.pts = 1;
        res.qts = 0;
        res.date = (int) (System.currentTimeMillis() / 1000L);
        res.seq = 1;
        res.unread_count = 0;
        return res;
    }

    private static TLRPC.TL_config shimConfig() {
        final int now = (int) (System.currentTimeMillis() / 1000L);
        final TLRPC.TL_config res = new TLRPC.TL_config();
        res.flags = 0;
        res.default_p2p_contacts = false;
        res.blocked_mode = false;
        res.date = now;
        res.expires = now + 24 * 60 * 60;
        res.test_mode = false;
        res.this_dc = ShimConfig.FAKE_DC;
        final TLRPC.TL_dcOption dc = new TLRPC.TL_dcOption();
        dc.flags = 0;
        dc.id = ShimConfig.FAKE_DC;
        dc.ip_address = "127.0.0.1";
        dc.port = 443;
        res.dc_options.add(dc);
        res.dc_txt_domain_name = "tgdelta.invalid";
        res.chat_size_max = 200;
        res.megagroup_size_max = 200000;
        res.forwarded_count_max = 100;
        res.online_update_period_ms = 210000;
        res.offline_blur_timeout_ms = 5000;
        res.offline_idle_timeout_ms = 30000;
        res.online_cloud_timeout_ms = 300000;
        res.notify_cloud_delay_ms = 30000;
        res.notify_default_delay_ms = 1500;
        res.push_chat_period_ms = 60000;
        res.push_chat_limit = 2;
        res.edit_time_limit = 172800;
        res.revoke_time_limit = 172800;
        res.revoke_pm_time_limit = 172800;
        res.rating_e_decay = 2419200;
        res.stickers_recent_limit = 30;
        res.channels_read_media_period = 604800;
        res.tmp_sessions = 0;
        res.call_receive_timeout_ms = 10000;
        res.call_ring_timeout_ms = 30000;
        res.call_connect_timeout_ms = 20000;
        res.call_packet_timeout_ms = 10000;
        res.me_url_prefix = "https://t.me/";
        res.caption_length_max = 1024;
        res.message_length_max = 4096;
        res.webfile_dc_id = ShimConfig.FAKE_DC;
        final TLRPC.TL_reactionEmoji reaction = new TLRPC.TL_reactionEmoji();
        reaction.emoticon = "\uD83D\uDC4D";
        res.reactions_default = reaction;
        return res;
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
