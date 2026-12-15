package com.example.slotbooking.service.impl;

import com.example.slotbooking.service.SlotLockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;

@Service
public class RedisSlotLockService implements SlotLockService {

    private static final Logger log = LoggerFactory.getLogger(RedisSlotLockService.class);
    private static final String KEY_PREFIX = "lock:slot:";

    private static final String RELEASE_LUA =
            "if redis.call('get', KEYS[1]) == ARGV[1] then " +
            "  return redis.call('del', KEYS[1]) " +
            "else " +
            "  return 0 " +
            "end";

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<Long> releaseScript;
    private final Duration lockTtl;

    public RedisSlotLockService(StringRedisTemplate redisTemplate,
                                @Value("${app.booking.hold-ttl-seconds:120}") long holdTtlSeconds) {
        this.redisTemplate = redisTemplate;
        this.lockTtl = Duration.ofSeconds(holdTtlSeconds);
        this.releaseScript = new DefaultRedisScript<>();
        this.releaseScript.setScriptText(RELEASE_LUA);
        this.releaseScript.setResultType(Long.class);
    }

    @Override
    public String acquireLock(Long slotId) {
        String key = KEY_PREFIX + slotId;
        String token = UUID.randomUUID().toString();
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, token, lockTtl);
        boolean ok = Boolean.TRUE.equals(acquired);
        log.info("Redis lock acquire slotId={} acquired={} ttlSeconds={}", slotId, ok, lockTtl.getSeconds());
        return ok ? token : null;
    }

    @Override
    public void releaseLock(Long slotId, String token) {
        if (token == null) {
            return;
        }
        String key = KEY_PREFIX + slotId;
        try {
            Long result = redisTemplate.execute(releaseScript, Collections.singletonList(key), token);
            log.info("Redis lock release slotId={} released={}", slotId, result);
        } catch (Exception e) {
            log.warn("Failed to release redis lock for slotId={}", slotId, e);
        }
    }

    @Override
    public boolean isLocked(Long slotId) {
        String key = KEY_PREFIX + slotId;
        Boolean exists = redisTemplate.hasKey(key);
        return Boolean.TRUE.equals(exists);
    }
}
