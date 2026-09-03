package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class CanonicalJsonTest {
    @Test
    public void recursivelySortsKeysLikeCollector() throws Exception {
        JSONObject value = new JSONObject()
                .put("z", 2)
                .put("a", new JSONObject().put("y", true).put("b", "line\nvalue"))
                .put("m", new JSONArray().put(3).put("x"));
        assertEquals("{\"a\":{\"b\":\"line\\nvalue\",\"y\":true},\"m\":[3,\"x\"],\"z\":2}",
                CanonicalJson.encode(value));
    }

    @Test
    public void preservesValidSurrogatePairButEscapesLoneSurrogate() {
        String emoji = "\uD83D\uDE00";
        assertEquals("\"" + emoji + "\"", CanonicalJson.encode(emoji));
        assertEquals("\"\\ud83d\"", CanonicalJson.encode("\uD83D"));
    }
}
