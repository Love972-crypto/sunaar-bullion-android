package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;

public class EcdsaP1363Test {
    @Test
    public void randomizedDerConversionKeepsHighBitComponentsValid() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair keyPair = generator.generateKeyPair();
        boolean observedSignPadding = false;
        for (int index = 0; index < 300; index++) {
            byte[] payload = ("signed-payload-" + index).getBytes(StandardCharsets.UTF_8);
            Signature signer = Signature.getInstance("SHA256withECDSA");
            signer.initSign(keyPair.getPrivate());
            signer.update(payload);
            byte[] der = signer.sign();
            int rLength = der[3] & 0xff;
            int sTagOffset = 4 + rLength;
            int sLength = der[sTagOffset + 1] & 0xff;
            observedSignPadding |= rLength == 33 && der[4] == 0;
            observedSignPadding |= sLength == 33 && der[sTagOffset + 2] == 0;
            byte[] p1363 = EcdsaP1363.derToP1363(der, 32);
            assertEquals(64, p1363.length);

            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(keyPair.getPublic());
            verifier.update(payload);
            assertTrue(verifier.verify(toDer(p1363)));
        }
        assertTrue("randomized run must exercise DER sign padding", observedSignPadding);
    }

    private static byte[] toDer(byte[] p1363) {
        byte[] r = integer(Arrays.copyOfRange(p1363, 0, 32));
        byte[] s = integer(Arrays.copyOfRange(p1363, 32, 64));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.write(0x30);
        output.write(r.length + s.length + 4);
        output.write(0x02);
        output.write(r.length);
        output.write(r, 0, r.length);
        output.write(0x02);
        output.write(s.length);
        output.write(s, 0, s.length);
        return output.toByteArray();
    }

    private static byte[] integer(byte[] raw) {
        int first = 0;
        while (first < raw.length - 1 && raw[first] == 0) first++;
        byte[] stripped = Arrays.copyOfRange(raw, first, raw.length);
        if ((stripped[0] & 0x80) == 0) return stripped;
        byte[] padded = new byte[stripped.length + 1];
        System.arraycopy(stripped, 0, padded, 1, stripped.length);
        return padded;
    }
}
