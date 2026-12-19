package com.tracelens.service.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.exception.BadRequestException;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Encrypts sensitive credential fields inside integration configuration JSON at rest using AES-256-GCM
 * and masks them before returning integration metadata in API responses.
 */
@Component
public class IntegrationSecretCipher {

    public static final String MASKED_VALUE = "••••••••";
    private static final String ENCRYPTED_WRAPPER_KEY = "__enc";
    private static final String AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final int MIN_KEY_BYTES = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password",
            "secret",
            "token",
            "apikey",
            "api_key",
            "bearertoken",
            "bearer_token",
            "authheader",
            "auth_header",
            "privatekey",
            "private_key",
            "clientsecret",
            "client_secret",
            "credentials"
    );

    private final SecretKey secretKey;
    private final ObjectMapper objectMapper;

    public IntegrationSecretCipher(AppProperties appProperties, ObjectMapper objectMapper) {
        String rawKey = appProperties.security().integration() == null
                ? null
                : appProperties.security().integration().encryptionKey();
        if (rawKey == null || rawKey.isBlank() || rawKey.getBytes(StandardCharsets.UTF_8).length < MIN_KEY_BYTES) {
            throw new IllegalStateException(
                    "INTEGRATION_ENCRYPTION_KEY environment variable must be configured with at least 32 bytes");
        }
        this.secretKey = deriveAesKey(rawKey);
        this.objectMapper = objectMapper;
    }

    public String encryptAndSerialize(
            Map<String, Object> incomingConfig,
            String existingEncryptedJson
    ) {
        Map<String, Object> existingMap = parseExistingMap(existingEncryptedJson);
        Map<String, Object> processed = processForStorage(incomingConfig, existingMap);
        try {
            return objectMapper.writeValueAsString(processed);
        } catch (JsonProcessingException ex) {
            throw new BadRequestException("Invalid integration configuration structure");
        }
    }

    public Map<String, Object> sanitizeForResponse(String storedJson) {
        Map<String, Object> storedMap = parseExistingMap(storedJson);
        return sanitizeMap(storedMap);
    }

    public Map<String, Object> decryptForAdapter(String storedJson) {
        Map<String, Object> storedMap = parseExistingMap(storedJson);
        return decryptMap(storedMap);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> processForStorage(
            Map<String, Object> incoming,
            Map<String, Object> existing
    ) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (incoming == null) {
            return result;
        }
        for (Map.Entry<String, Object> entry : incoming.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            Object existingVal = existing == null ? null : existing.get(key);

            if (value instanceof Map<?, ?> nestedMap) {
                Map<String, Object> existingNested = existingVal instanceof Map<?, ?> m
                        ? (Map<String, Object>) m
                        : null;
                result.put(key, processForStorage((Map<String, Object>) nestedMap, existingNested));
            } else if (isSensitiveKey(key) && value instanceof String strVal) {
                if (MASKED_VALUE.equals(strVal) && existingVal != null) {
                    result.put(key, existingVal);
                } else if (!strVal.isBlank()) {
                    result.put(key, Map.of(ENCRYPTED_WRAPPER_KEY, encryptString(strVal)));
                }
            } else {
                result.put(key, value);
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> sanitizeMap(Map<String, Object> source) {
        Map<String, Object> sanitized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (isEncryptedEnvelope(value)) {
                sanitized.put(key, MASKED_VALUE);
            } else if (value instanceof Map<?, ?> nested) {
                sanitized.put(key, sanitizeMap((Map<String, Object>) nested));
            } else if (isSensitiveKey(key) && value != null) {
                sanitized.put(key, MASKED_VALUE);
            } else {
                sanitized.put(key, value);
            }
        }
        return sanitized;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> decryptMap(Map<String, Object> source) {
        Map<String, Object> decrypted = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (isEncryptedEnvelope(value)) {
                String cipherText = (String) ((Map<?, ?>) value).get(ENCRYPTED_WRAPPER_KEY);
                decrypted.put(key, decryptString(cipherText));
            } else if (value instanceof Map<?, ?> nested) {
                decrypted.put(key, decryptMap((Map<String, Object>) nested));
            } else {
                decrypted.put(key, value);
            }
        }
        return decrypted;
    }

    private boolean isEncryptedEnvelope(Object value) {
        return value instanceof Map<?, ?> map
                && map.size() == 1
                && map.get(ENCRYPTED_WRAPPER_KEY) instanceof String;
    }

    private boolean isSensitiveKey(String key) {
        if (key == null) {
            return false;
        }
        String normalized = key.trim().toLowerCase(Locale.ROOT);
        if (SENSITIVE_KEYS.contains(normalized)) {
            return true;
        }
        return normalized.contains("secret")
                || normalized.contains("password")
                || normalized.contains("token")
                || normalized.contains("apikey")
                || normalized.contains("api_key");
    }

    private Map<String, Object> parseExistingMap(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Corrupted stored integration configuration", ex);
        }
    }

    private String encryptString(String plaintext) {
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            SECURE_RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(iv.length + encrypted.length);
            buffer.put(iv);
            buffer.put(encrypted);
            return Base64.getEncoder().encodeToString(buffer.array());
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to encrypt integration secret", ex);
        }
    }

    private String decryptString(String encoded) {
        try {
            byte[] combined = Base64.getDecoder().decode(encoded);
            ByteBuffer buffer = ByteBuffer.wrap(combined);
            byte[] iv = new byte[GCM_IV_LENGTH];
            buffer.get(iv);
            byte[] encrypted = new byte[buffer.remaining()];
            buffer.get(encrypted);
            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to decrypt integration secret", ex);
        }
    }

    private SecretKey deriveAesKey(String rawKey) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = digest.digest(rawKey.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(keyBytes, "AES");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
