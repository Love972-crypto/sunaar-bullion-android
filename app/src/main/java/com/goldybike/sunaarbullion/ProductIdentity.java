package com.goldybike.sunaarbullion;

import java.util.regex.Pattern;

final class ProductIdentity {
    private static final Pattern SAFE_SCRIP = Pattern.compile("[A-Z0-9][A-Z0-9._:-]{0,79}");
    private static final Pattern VERSION_SUFFIX = Pattern.compile("[A-Za-z0-9_-]{12}");

    private ProductIdentity() {}

    static boolean isValid(String productKey, String scripCode) {
        String key = productKey == null ? "" : productKey;
        String scrip = scripCode == null ? "" : scripCode;
        if (!key.equals(TextNormalizer.clean(key, 180))
                || !scrip.equals(TextNormalizer.clean(scrip, 80))) return false;
        if (!SAFE_SCRIP.matcher(scrip).matches()) return false;
        String prefix = "ARIHANT:" + scrip + ":";
        return key.startsWith(prefix)
                && VERSION_SUFFIX.matcher(key.substring(prefix.length())).matches();
    }
}
