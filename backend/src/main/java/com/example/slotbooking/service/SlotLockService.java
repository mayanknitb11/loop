package com.example.slotbooking.service;

public interface SlotLockService {

    /**
     * Tries to acquire a lock for the given slot.
     * @return lock token if acquired, null otherwise
     */
    String acquireLock(Long slotId);

    /**
     * Releases lock only if token matches.
     */
    void releaseLock(Long slotId, String token);

    /**
     * Checks if lock exists for slot (used for expiry/diagnostics).
     */
    boolean isLocked(Long slotId);
}
