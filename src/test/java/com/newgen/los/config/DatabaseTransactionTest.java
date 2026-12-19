package com.newgen.los.config;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DatabaseTransactionTest {
    @Test
    void rollsBackAndClosesConnectionWhenWorkFails() {
        AtomicInteger commits = new AtomicInteger();
        AtomicInteger rollbacks = new AtomicInteger();
        AtomicInteger closes = new AtomicInteger();
        Database database = new Database(() -> connection(commits, rollbacks, closes));

        assertThrows(IllegalStateException.class, () -> database.inTransaction(connection -> {
            throw new IllegalStateException("simulated failure");
        }));

        assertEquals(0, commits.get());
        assertEquals(1, rollbacks.get());
        assertEquals(1, closes.get());
    }

    @Test
    void commitsAndClosesConnectionWhenWorkSucceeds() throws Exception {
        AtomicInteger commits = new AtomicInteger();
        AtomicInteger rollbacks = new AtomicInteger();
        AtomicInteger closes = new AtomicInteger();
        Database database = new Database(() -> connection(commits, rollbacks, closes));

        String result = database.inTransaction(connection -> "ok");

        assertEquals("ok", result);
        assertEquals(1, commits.get());
        assertEquals(0, rollbacks.get());
        assertEquals(1, closes.get());
    }

    private static Connection connection(AtomicInteger commits, AtomicInteger rollbacks,
                                         AtomicInteger closes) {
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "commit" -> {
                        commits.incrementAndGet();
                        yield null;
                    }
                    case "rollback" -> {
                        rollbacks.incrementAndGet();
                        yield null;
                    }
                    case "close" -> {
                        closes.incrementAndGet();
                        yield null;
                    }
                    default -> null;
                });
    }
}
