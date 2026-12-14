package org.tgdelta.util;

import java.util.Collection;

/** TGDELTA: tiny stand-in for the Delta Chat Android `Util` helpers used by the wrappers. */
public final class TgdUtil {
    private TgdUtil() {}

    public static boolean contains(int[] collection, int value) {
        if (collection == null) {
            return false;
        }
        for (int v : collection) {
            if (v == value) {
                return true;
            }
        }
        return false;
    }

    public static boolean contains(Collection<Integer> collection, int value) {
        if (collection == null) {
            return false;
        }
        for (Integer v : collection) {
            if (v != null && v == value) {
                return true;
            }
        }
        return false;
    }
}
