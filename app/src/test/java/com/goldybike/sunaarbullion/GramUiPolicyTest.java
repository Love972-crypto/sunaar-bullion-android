package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class GramUiPolicyTest {
    @Test public void visibleUiUsesOnlyGramQuantityAndHasNoManualEnrollmentPanel()
            throws Exception {
        String strings = read("app/src/main/res/values/strings.xml");
        String layout = read("app/src/main/res/layout/activity_main.xml");
        String activity = read(
                "app/src/main/java/com/goldybike/sunaarbullion/MainActivity.java");
        String product = read(
                "app/src/main/java/com/goldybike/sunaarbullion/LiveProduct.java");
        String visibleSources = (strings + layout + activity + product).toLowerCase();

        assertTrue(strings.contains("Quantity (GM)"));
        assertTrue(activity.contains("\"Quantity: \" + receipt.quantityGrams"));
        assertFalse(visibleSources.contains("lots / qty"));
        assertFalse(visibleSources.contains("1 lot"));
        assertFalse(visibleSources.contains("approval code"));
        assertFalse(visibleSources.contains("approvalpanel"));
        assertFalse(visibleSources.contains("copyapproval"));
    }

    private static String read(String relative) throws Exception {
        Path path = Path.of(relative);
        if (!Files.exists(path) && relative.startsWith("app/")) {
            path = Path.of(relative.substring(4));
        }
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }
}
