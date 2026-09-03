package com.goldybike.sunaarbullion;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import javax.net.ssl.HttpsURLConnection;

public final class NetworkClient {
    private static final int MAX_RESPONSE_BYTES = 64 * 1024;

    public Response post(String endpoint, JSONObject payload, String token) throws Exception {
        URL url = new URL(endpoint);
        if (!isAllowedCollectorUrl(url)) {
            throw new SecurityException("Collector origin is not allowed");
        }
        HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(12_000);
        connection.setReadTimeout(12_000);
        connection.setDoOutput(true);
        connection.setUseCaches(false);
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("X-Sunaar-Client", AppConstants.APP_VERSION);
        if (token != null && !token.isEmpty()) {
            connection.setRequestProperty("Authorization", "Bearer " + token);
        }
        byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
        if (body.length > 20_000) throw new IllegalArgumentException("Collector payload is too large");
        connection.setFixedLengthStreamingMode(body.length);
        try {
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String raw = stream == null ? "" : readLimited(stream);
            JSONObject json;
            try {
                json = raw.isEmpty() ? new JSONObject() : new JSONObject(raw);
            } catch (Exception ignored) {
                json = new JSONObject().put("message", "Collector returned an invalid response");
            }
            return new Response(status, json);
        } finally {
            connection.disconnect();
        }
    }

    static boolean isAllowedCollectorUrl(URL url) {
        return url != null
                && "https".equalsIgnoreCase(url.getProtocol())
                && AppConstants.COLLECTOR_HOST.equalsIgnoreCase(url.getHost())
                && url.getPort() == -1
                && (url.getUserInfo() == null || url.getUserInfo().isEmpty());
    }

    private static String readLimited(InputStream stream) throws Exception {
        try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > MAX_RESPONSE_BYTES) throw new IllegalStateException("Collector response is too large");
                output.write(buffer, 0, read);
            }
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    public static final class Response {
        public final int status;
        public final JSONObject data;

        Response(int status, JSONObject data) {
            this.status = status;
            this.data = data;
        }

        public boolean isSuccessful() {
            return status >= HttpURLConnection.HTTP_OK && status < 300;
        }
    }
}
