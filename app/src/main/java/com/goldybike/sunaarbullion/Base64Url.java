package com.goldybike.sunaarbullion;

import android.util.Base64;

public final class Base64Url {
    private Base64Url() {}

    public static String encode(byte[] input) {
        return Base64.encodeToString(input, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
    }

    public static byte[] decode(String input) {
        return Base64.decode(input, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
    }
}
