package io.github.asturis.ersystem.persistence;

import io.github.asturis.ersystem.exception.ConflictException;
import io.github.asturis.ersystem.model.*;
import io.github.asturis.ersystem.repository.EventQuery;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Real concurrency, not a simulation: many threads, each with its own connection to the same database
 * file, try to buy the last seats at the same moment. Every thread holds the same stale event object
 * that still shows all seats free, so the Java check passes for all of them and only the database
 * trigger stands between them and overselling. Repeated to catch timing-dependent failures.
 */
class ConcurrencyTest {
    private static final int SEATS = 5;
    private static final int BUYERS = 24;

    @RepeatedTest(3) void simultaneousBuyersNeverOversellAnEvent(@TempDir Path dir) throws Exception {
        String url = "jdbc:sqlite:" + dir.resolve("load.db");
        Event stale;
        List<User> buyers = new ArrayList<>();
        try (var setup = new SqliteDatabase(url)) {
            var data = setup.repositories();
            var venue = new Venue(data.venues().save(new Venue(0, "Hall", 100)), "Hall", 100);
            var speaker = new Speaker(data.speakers().save(new Speaker(0, "Ada Brooks")), "Ada Brooks");
            data.events().save(new Workshop(new Event.Details(0, "Popular", venue,
                    LocalDateTime.now().plusDays(3).withNano(0), 60, speaker, SEATS, 1500)));
            stale = data.events().find(EventQuery.all()).getFirst();
            // Accounts are inserted directly: a real password hash takes ~0.3 s each and is not under test.
            try (var connection = DriverManager.getConnection(url); var insert = connection.prepareStatement(
                    "INSERT INTO users(first_name, last_name, email, login, password_hash, role) VALUES(?, 'Buyer', ?, ?, 'x.y', 'PARTICIPANT')")) {
                for (int i = 0; i < BUYERS; i++) {
                    insert.setString(1, "Guest" + (char) ('a' + i));
                    insert.setString(2, "buyer" + i + "@example.com");
                    insert.setString(3, "buyer" + i);
                    insert.executeUpdate();
                }
            }
            for (int i = 0; i < BUYERS; i++) buyers.add(data.accounts().findByEmail("buyer" + i + "@example.com").orElseThrow());
        }
        assertEquals(SEATS, stale.available());

        var pool = Executors.newFixedThreadPool(BUYERS);
        var ready = new CountDownLatch(BUYERS);
        var go = new CountDownLatch(1);
        var sold = new AtomicInteger();
        Map<String, Integer> refusals = new ConcurrentHashMap<>();
        List<Future<?>> results = new ArrayList<>();
        try {
            for (User buyer : buyers) {
                results.add(pool.submit(() -> {
                    try (var own = new SqliteDatabase(url)) {
                        ready.countDown();
                        go.await();
                        own.repositories().bookings().reserve(buyer, stale, Event.Ticket.STANDARD);
                        sold.incrementAndGet();
                    } catch (ConflictException refused) {
                        refusals.merge(refused.getMessage(), 1, Integer::sum);
                    }
                    return null;
                }));
            }
            assertTrue(ready.await(30, TimeUnit.SECONDS), "all connections opened");
            go.countDown();
            for (var result : results) result.get(60, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertEquals(SEATS, sold.get(), "exactly the free seats were sold");
        assertEquals(Map.of("This event is full.", BUYERS - SEATS), refusals, "everyone else got a clear refusal");
        try (var check = new SqliteDatabase(url)) {
            var event = check.repositories().events().find(EventQuery.all()).getFirst();
            assertEquals(SEATS, event.sales().booked());
            assertEquals(SEATS * 1500L, event.sales().revenue());
        }
    }
}
