package ru.weximus.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Random;

public class TokenUtil {
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Random RANDOM = new SecureRandom();

    private static final String SECRET_KEY = "Fjejchu3HuFhu34hfuHUFhu4hf4uqd#hugpse";

    public static String generateRandomToken(int length) {
        String letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
        StringBuilder token = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            token.append(letters.charAt(RANDOM.nextInt(letters.length())));
        }
        return token.toString();
    }

    public static String createSignature(String data, String randomToken, long timestamp) {
        try {
            String toSign = data + "|" + randomToken + "|" + timestamp;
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

    public static boolean verifySignature(
            String data,
            String randomToken,
            long timestamp,
            String receivedSignature
    ) {
        String expectedSignature = createSignature(data, randomToken, timestamp);
        return expectedSignature.equals(receivedSignature);
    }
}