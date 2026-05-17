package com.yuno.payments.idempotency;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * Idempotency Store backed by Redis.
 *
 * Prevents duplicate payment processing when a client retries the same request
 * (e.g. due to network timeouts). On the first request, the payment ID is stored
 * against the idempotency key. Subsequent requests with the same key receive
 * the same payment ID without re-processing.
 *
 * TTL: 24 hours (industry standard for idempotency windows).
 *
 * Key format: "idempotency:{idempotencyKey}"
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdempotencyStore {

    private static final String KEY_PREFIX = "idempotency:";
    private static final Duration TTL = Duration.ofHours(24);

    private final RedisTemplate<String, String> redisTemplate;

    /**
     * Store a mapping from idempotency key → payment ID.
     * No-op if the key already exists (first-write-wins semantics).
     *
     * @param idempotencyKey client-supplied key
     * @param paymentId      UUID of the created payment as string
     * @return true if this was a new key (first request), false if duplicate
     */
    public boolean store(String idempotencyKey, String paymentId) {
        String redisKey = buildKey(idempotencyKey);
        Boolean isNew = redisTemplate.opsForValue().setIfAbsent(redisKey, paymentId, TTL);
        boolean stored = Boolean.TRUE.equals(isNew);
        if (!stored) {
            log.info("Idempotency hit for key={}, existing paymentId={}", idempotencyKey, paymentId);
        }
        return stored;
    }

    /**
     * Look up a previously stored payment ID by idempotency key.
     *
     * @return Optional containing the payment ID if found, empty otherwise
     */
    public Optional<String> lookup(String idempotencyKey) {
        String value = redisTemplate.opsForValue().get(buildKey(idempotencyKey));
        return Optional.ofNullable(value);
    }

    /**
     * Check whether an idempotency key has already been used.
     */
    public boolean exists(String idempotencyKey) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(buildKey(idempotencyKey)));
    }

    /**
     * Remove an idempotency key (used in tests / cleanup only).
     */
    public void delete(String idempotencyKey) {
        redisTemplate.delete(buildKey(idempotencyKey));
    }

    private String buildKey(String idempotencyKey) {
        return KEY_PREFIX + idempotencyKey;
    }
}
