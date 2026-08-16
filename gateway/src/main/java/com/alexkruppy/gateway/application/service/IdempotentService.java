package com.alexkruppy.gateway.application.service;

import com.alexkruppy.gateway.application.IdempotencyConflictException;
import com.alexkruppy.gateway.application.port.out.IdempotencyStore;
import com.alexkruppy.gateway.application.port.out.IdempotencyStore.IdempotencyEntry;
import com.alexkruppy.gateway.domain.payment.IdempotencyKey;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.function.Supplier;

/**
 * Shared idempotency handling for mutating use cases.
 *
 * <p>The key is reserved first with a database-level {@code ON CONFLICT DO
 * NOTHING} insert. A concurrent request with the same key blocks on the unique
 * index until the first transaction commits, then reads the stored response
 * instead of executing twice. A reused key with a different payload is a
 * conflict.</p>
 */
public abstract class IdempotentService {

    private final IdempotencyStore idempotencyStore;
    private final ObjectMapper objectMapper;

    protected IdempotentService(IdempotencyStore idempotencyStore, ObjectMapper objectMapper) {
        this.idempotencyStore = idempotencyStore;
        this.objectMapper = objectMapper;
    }

    protected <T> T replayOrExecute(IdempotencyKey key, Object request, Class<T> responseType, Supplier<T> execute) {
        String requestHash = sha256Hex(request);
        boolean reserved = idempotencyStore.tryReserve(key, requestHash);
        if (!reserved) {
            IdempotencyEntry existing = idempotencyStore.findByKey(key)
                    .orElseThrow(() -> new IllegalStateException("Idempotency record for key " + key + " disappeared"));
            if (!existing.requestHash().equals(requestHash)) {
                throw new IdempotencyConflictException(key);
            }
            return read(existing.responseJson(), responseType);
        }
        T result = execute.get();
        idempotencyStore.complete(key, write(result));
        return result;
    }

    private String sha256Hex(Object request) {
        try {
            byte[] json = objectMapper.writeValueAsBytes(request);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(json));
        } catch (NoSuchAlgorithmException | JsonProcessingException e) {
            throw new IllegalStateException("Could not hash request", e);
        }
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize response", e);
        }
    }

    private <T> T read(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not deserialize stored response", e);
        }
    }
}
