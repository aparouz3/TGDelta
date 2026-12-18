package org.tgdelta.core;

import android.util.Log;

/**
 * TGDELTA: Delta Chat account boundary. P3 only calls {@link #ensureAccount()}
 * from the fake auth.signIn handler as a placeholder; P4 will create/open the
 * Delta Chat profile here. Keep this method cheap and idempotent.
 */
public final class DcBackend {
    private static final String TAG = "TGDELTA";

    private DcBackend() {}

    public static void ensureAccount() {
        // P3 placeholder: P4 wires the Delta Chat account/profile here.
        Log.d(TAG, "DcBackend.ensureAccount(): placeholder");
    }
}
