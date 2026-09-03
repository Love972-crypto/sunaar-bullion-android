package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class VendorRefreshPolicyTest {
    @Test public void everyVendorScreenLoadUsesTheLiveDirectoryAndRefreshesRenamedVendor()
            throws Exception {
        String source = readMainActivity();
        String showLogin = between(
                source, "private void showLogin()", "private void showIntentForm(");
        String loadVendors = between(
                source, "private void loadVendors()", "private void showLogin()");
        String pair = between(
                source, "private void pairSelectedVendor()", "private void setPairingBusy(");

        assertTrue(showLogin.contains("loadVendors();"));
        assertTrue(loadVendors.contains("new PairingClient(this).listVendors()"));
        assertTrue(pair.contains("refreshVendorName(existing, vendor.vendorName)"));
        assertFalse(showLogin.contains("showIntentForm("));
    }

    private static String between(String source, String start, String end) {
        int from = source.indexOf(start);
        int to = source.indexOf(end, from + start.length());
        if (from < 0 || to < 0) throw new AssertionError("Policy source block missing");
        return source.substring(from, to);
    }

    private static String readMainActivity() throws Exception {
        Path path = Path.of(
                "app/src/main/java/com/goldybike/sunaarbullion/MainActivity.java");
        if (!Files.exists(path)) {
            path = Path.of("src/main/java/com/goldybike/sunaarbullion/MainActivity.java");
        }
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }
}
