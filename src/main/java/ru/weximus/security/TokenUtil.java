package ru.weximus.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class TokenUtil {
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Random RANDOM = new SecureRandom();
    private static final ConcurrentHashMap<String, Long> usedNonces = new ConcurrentHashMap<>();

    private static final String SECRET_KEY = "Fjejchu3HuFhu34hfuHUFhu4hf4uqd#hugpse";

    static {
        new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(TimeUnit.MINUTES.toMillis(5));
                    cleanupOldNonces();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, "NonceCleanupThread").start();
    }

    public static String generateRandomToken(int length) {
        String letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
        StringBuilder token = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            token.append(letters.charAt(RANDOM.nextInt(letters.length())));
        }
        return token.toString();
    }

    public static String generateNonce() {
        return generateRandomToken(16);
    }

    public static String createSignature(String method, String uri, String body,
                                         String randomToken, long timestamp, String nonce) {
        try {
            String toSign = method + "|" + uri + "|" +
                    (body != null ? hashBody(body) : "NULL") + "|" +
                    randomToken + "|" + timestamp + "|" + nonce;

            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            SecretKeySpec secretKeySpec = new SecretKeySpec(
                    SECRET_KEY.getBytes(StandardCharsets.UTF_8),
                    HMAC_ALGORITHM
            );
            mac.init(secretKeySpec);
            byte[] signatureBytes = mac.doFinal(toSign.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signatureBytes);
        } catch (Exception e) {
            throw new RuntimeException("Error creating signature", e);
        }
    }

    private static String hashBody(String body) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(body.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            return "ERROR";
        }
    }

    public static boolean validateNonce(String nonce, long timestamp) {
        if (usedNonces.containsKey(nonce)) {
            return false;
        }

        long currentTime = System.currentTimeMillis();
        if (Math.abs(currentTime - timestamp) > TimeUnit.MINUTES.toMillis(5)) {
            return false;
        }

        usedNonces.put(nonce, currentTime);
        return true;
    }

    private static void cleanupOldNonces() {
        long cutoff = System.currentTimeMillis() - TimeUnit.MINUTES.toMillis(10);
        usedNonces.entrySet().removeIf(entry -> entry.getValue() < cutoff);
    }

    public static boolean verifySignature(String method, String uri, String body,
                                          String randomToken, long timestamp,
                                          String nonce, String receivedSignature) {
        if (!validateNonce(nonce, timestamp)) {
            return false;
        }

        String expectedSignature = createSignature(method, uri, body, randomToken, timestamp, nonce);
        return expectedSignature.equals(receivedSignature);
    }
}