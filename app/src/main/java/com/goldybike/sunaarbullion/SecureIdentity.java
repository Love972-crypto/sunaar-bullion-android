package com.goldybike.sunaarbullion;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;

public final class SecureIdentity {
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String SIGNING_ALIAS = "sunaar_bullion_p256_v1";
    private final Context context;

    public SecureIdentity(Context context) {
        this.context = context.getApplicationContext();
    }

    public synchronized KeyPair getOrCreate() throws Exception {
        KeyStore store = KeyStore.getInstance(ANDROID_KEYSTORE);
        store.load(null);
        if (store.containsAlias(SIGNING_ALIAS)) {
            KeyStore.PrivateKeyEntry entry = (KeyStore.PrivateKeyEntry) store.getEntry(SIGNING_ALIAS, null);
            return new KeyPair(entry.getCertificate().getPublicKey(), entry.getPrivateKey());
        }
        KeyPairGenerator generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE);
        generator.initialize(new KeyGenParameterSpec.Builder(
                SIGNING_ALIAS,
                KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setUserAuthenticationRequired(false)
                .build());
        return generator.generateKeyPair();
    }

    public JSONObject publicJwk() throws Exception {
        ECPublicKey publicKey = (ECPublicKey) getOrCreate().getPublic();
        try {
            return new JSONObject()
                    .put("kty", "EC")
                    .put("crv", "P-256")
                    .put("x", Base64Url.encode(toUnsigned32(publicKey.getW().getAffineX())))
                    .put("y", Base64Url.encode(toUnsigned32(publicKey.getW().getAffineY())))
                    .put("ext", true)
                    .put("key_ops", new JSONArray().put("verify"));
        } catch (JSONException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public String deviceId() throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(CanonicalJson.encode(publicJwk()).getBytes(StandardCharsets.UTF_8));
        return "dev_" + Base64Url.encode(digest).substring(0, 24);
    }

    public String sign(JSONObject envelope) throws Exception {
        PrivateKey key = getOrCreate().getPrivate();
        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(key);
        signer.update(CanonicalJson.encode(envelope).getBytes(StandardCharsets.UTF_8));
        return Base64Url.encode(EcdsaP1363.derToP1363(signer.sign(), 32));
    }

    private static byte[] toUnsigned32(BigInteger value) {
        byte[] encoded = value.toByteArray();
        int start = encoded.length == 33 && encoded[0] == 0 ? 1 : 0;
        int length = encoded.length - start;
        if (length > 32) throw new IllegalArgumentException("P-256 coordinate is too large");
        byte[] output = new byte[32];
        System.arraycopy(encoded, start, output, 32 - length, length);
        return output;
    }
}
