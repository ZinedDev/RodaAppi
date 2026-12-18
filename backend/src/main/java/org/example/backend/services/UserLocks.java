package org.example.backend.services;

import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Sperren pro Person, damit "Limit prüfen" und "speichern" für eine Person nie gleichzeitig doppelt laufen
 * (sonst kommen parallele Anfragen alle durch die Prüfung). Gilt innerhalb eines Servers; die App läuft
 * auf genau einem Server. Feste Anzahl, damit der Speicher nicht mit den Nutzern wächst.
 */
final class UserLocks {

    private static final int LOCK_COUNT = 64;
    private final ReentrantLock[] locks = new ReentrantLock[LOCK_COUNT];

    UserLocks() {
        for (int i = 0; i < locks.length; i++) {
            locks[i] = new ReentrantLock();
        }
    }

    <T> T with(String userId, Supplier<T> action) {
        ReentrantLock lock = locks[Math.floorMod(userId.hashCode(), LOCK_COUNT)];
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }
}
