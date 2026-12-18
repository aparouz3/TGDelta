package org.tgdelta.shim;

/**
 * TGDELTA: static test identity for the P3 fake login. This is a synthetic
 * account only; never put a real phone number or real Telegram user ID here.
 */
public final class ShimConfig {
    public static final long FAKE_USER_ID = 777000001L;
    public static final long FAKE_ACCESS_HASH = 0x777000001L;
    public static final String FAKE_PHONE = "+989****0000";
    public static final String FAKE_CODE = "12345";
    public static final String FAKE_FIRST_NAME = "TGDelta";
    public static final String FAKE_LAST_NAME = "User";
    public static final String FAKE_PHONE_HASH = "tgdelta-fixed";
    public static final int FAKE_DC = 2;

    private ShimConfig() {}
}
