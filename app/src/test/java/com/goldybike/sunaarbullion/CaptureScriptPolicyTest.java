package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;

public class CaptureScriptPolicyTest {
    @Test
    public void gatesOverlappingBuyBeforeArihantReceivesTheSecondClick() throws Exception {
        Path scriptPath = Path.of("app/src/main/res/raw/arihant_capture.js");
        if (!Files.exists(scriptPath)) scriptPath = Path.of("src/main/res/raw/arihant_capture.js");
        String script = new String(Files.readAllBytes(scriptPath), StandardCharsets.UTF_8);

        assertTrue(script.contains("BUY_LOCK_MS = 180000"));
        assertTrue(script.contains("document.addEventListener('click', handleBuyClick, { capture: true })"));
        assertTrue(script.contains("if (buyLocked)"));
        assertTrue(script.contains("event.preventDefault()"));
        assertTrue(script.contains("event.stopImmediatePropagation()"));
        assertTrue(script.contains("if (!captureIntent(mode))"));
    }
}
