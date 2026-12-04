package com.preppal.common;

import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * One at a time, per user, for the actions that check something and then change it: starting a round
 * (check the monthly allowance, then spend it), building a plan, and scoring a saved answer.
 *
 * <p>Without this, two requests from the same user arriving together (two tabs, a double submit that
 * got past the browser, a retry) can both pass the check before either has saved, and the allowance is
 * spent twice or an answer is scored twice. With it, the second request waits for the first to finish
 * and then sees its result.
 *
 * <p>This is an in-memory lock, so it is only a guarantee while the backend runs as a single instance,
 * which it does. Running more than one instance would need a database lock instead.
 */
@Component
public class UserLocks {

    private final ConcurrentHashMap<UUID, ReentrantLock> locks = new ConcurrentHashMap<>();

    public <T> T run(UUID userId, Supplier<T> work) {
        ReentrantLock lock = locks.computeIfAbsent(userId, id -> new ReentrantLock());
        lock.lock();
        try {
            return work.get();
        } finally {
            lock.unlock();
        }
    }
}
