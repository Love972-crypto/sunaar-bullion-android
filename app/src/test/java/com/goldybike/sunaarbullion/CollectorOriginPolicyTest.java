package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.net.URL;

public final class CollectorOriginPolicyTest {
    @Test
    public void productionEndpointsUseTheExactSecureHostingerOrigin() throws Exception {
        assertTrue(NetworkClient.isAllowedCollectorUrl(new URL(AppConstants.AUTH_ENDPOINT)));
        assertTrue(NetworkClient.isAllowedCollectorUrl(new URL(AppConstants.EVENT_ENDPOINT)));
    }

    @Test
    public void cleartextAndLookalikeOriginsAreRejected() throws Exception {
        assertFalse(NetworkClient.isAllowedCollectorUrl(
                new URL("http://" + AppConstants.COLLECTOR_HOST + "/webhook/test")));
        assertFalse(NetworkClient.isAllowedCollectorUrl(
                new URL("https://" + AppConstants.COLLECTOR_HOST + ".evil.example/webhook/test")));
        assertFalse(NetworkClient.isAllowedCollectorUrl(
                new URL("https://evil-" + AppConstants.COLLECTOR_HOST + "/webhook/test")));
        assertFalse(NetworkClient.isAllowedCollectorUrl(
                new URL("https://" + AppConstants.COLLECTOR_HOST + ":8443/webhook/test")));
        assertFalse(NetworkClient.isAllowedCollectorUrl(
                new URL("https://user@" + AppConstants.COLLECTOR_HOST + "/webhook/test")));
    }

    @Test
    public void retiredCloudCollectorIsRejected() throws Exception {
        assertFalse(NetworkClient.isAllowedCollectorUrl(new URL(
                "https://lovepreet11912259.app.n8n.cloud/webhook/sunaar-bullion-events")));
    }
}
