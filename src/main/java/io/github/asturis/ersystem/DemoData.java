package io.github.asturis.ersystem;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import static io.github.asturis.ersystem.Event.Kind.*;

/** Disposable sample program. Credentials exist only for the lifetime of a demo. */
final class DemoData {
    private DemoData() {}

    record Keys(String admin, String manager, String participant) {
        static Keys generate() {
            return new Keys(UUID.randomUUID().toString(), UUID.randomUUID().toString(), UUID.randomUUID().toString());
        }
    }

    private record Session(Event.Kind kind, String title, String host, String room, int day,
                           int hour, int seats, int cents, int guests, boolean sam) {}

    private static final List<Session> PROGRAM = List.of(
        new Session(Lecture, "The living city", "Ada Brooks", "Forum", 4, 17, 24, 0, 9, true),
        new Session(Workshop, "Wheel throwing", "Lina Petra", "Clay Studio", 5, 11, 8, 3200, 8, false),
        new Session(Concert, "Midnight jazz", "Blue Trio", "Jazz Club", 7, 20, 32, 2250, 12, true),
        new Session(Workshop, "Bookbinding", "Noah Park", "Paper Lab", 8, 14, 12, 1895, 11, false),
        new Session(Lecture, "Ocean archives", "Nia Santos", "Gallery", 10, 16, 40, 1250, 6, false),
        new Session(Concert, "Piano nocturnes", "Ema Silva", "Chapel", 11, 19, 18, 2900, 10, false),
        new Session(Workshop, "Film photography", "Theo Lane", "Darkroom", 12, 10, 10, 2750, 6, true),
        new Session(Lecture, "Design for all", "Ada Brooks", "Forum", 13, 18, 50, 900, 5, false),
        new Session(Concert, "Folk sessions", "River Duo", "Courtyard", 15, 19, 60, 1600, 8, false)
    );

    private static final List<String> GUESTS = List.of("Ivy King", "Leo Martin", "Marta Green", "Rosa Bell",
            "Finn Moore", "Kai Chen", "Alma Hill", "Omar Ali", "Tomas West", "Eva Fox", "Zoe Reed", "Luke Stone");

    /** Runs inside the migration transaction of a new database, so a failure leaves no samples. */
    static void populate(SqliteDatabase db, Keys keys) {
        var accounts = db.accounts();
        var schedule = db.schedule();
        var bookings = db.bookings();
        seedStaffAndSam(accounts, schedule, keys);
        var guests = new ArrayList<User>();
        for (String name : GUESTS) {
            String email = "guest" + name.replace(" ", "").toLowerCase(Locale.ROOT) + "@example.com";
            User user = participant(accounts, name, email);
            if (user != null) guests.add(user);
        }
        var sam = accounts.authenticate("sam", keys.participant());
        var today = LocalDate.now();
        for (Session session : PROGRAM) {
            var host = speaker(schedule, session.host());
            var start = today.plusDays(session.day()).atTime(session.hour(), 0);
            if (occupied(schedule, start, host, session.room())) continue;
            schedule.save(session.kind().create(new Event.Details(0, session.title(), session.room(), start,
                    host, session.seats(), session.cents(), 0, 0)));
            Event event = schedule.events().stream().filter(e -> e.data().start().equals(start)
                    && e.data().speaker().equals(host)).findFirst().orElseThrow();
            for (int i = 0; i < Math.min(guests.size(), session.guests()); i++) {
                User guest = guests.get((i + session.day()) % guests.size());
                bookings.reserve(guest, event, i % 3 == 0 ? Event.Ticket.Student : Event.Ticket.Standard);
            }
            if (session.sam() && sam != null)
                bookings.reserve(sam, event, session.kind() == Workshop ? Event.Ticket.Student : Event.Ticket.Standard);
        }
    }

    private static void seedStaffAndSam(AccountRepository accounts, ScheduleRepository schedule, Keys keys) {
        accounts.createAdmin("admin@example.com", keys.admin());
        accounts.save(new User(0, "Sam Lee", "sam@example.com", "sam", false, null), keys.participant());
        accounts.save(new User(0, "Morgan Vale", "manager@example.com", "morgan", false, Workshop), keys.manager());
        for (String name : List.of("Mila Woods", "Jonas Petrauskas", "North Quartet"))
            schedule.save(new Speaker(0, name));
        var day = LocalDate.now();
        var people = schedule.speakers();
        schedule.save(new Workshop(new Event.Details(0, "Printmaking studio", "Art Lab", day.plusDays(3).atTime(16, 0),
                people.get(1), 16, 2500, 0, 0)));
        schedule.save(new Lecture(new Event.Details(0, "Cities after dark", "Main Hall", day.plusDays(6).atTime(18, 30),
                people.get(0), 120, 1000, 0, 0)));
        schedule.save(new Concert(new Event.Details(0, "Strings at sunset", "Glass House", day.plusDays(9).atTime(20, 0),
                people.get(2), 400, 3500, 0, 0)));
    }

    // Never attach generated bookings to an existing account with a matching address.
    private static User participant(AccountRepository accounts, String name, String email) {
        if (accounts.findByEmail(email) != null) return null;
        String login = name.split(" ", 2)[0].toLowerCase(Locale.ROOT);
        accounts.save(new User(0, name, email, login, false, null), UUID.randomUUID().toString());
        return accounts.findByEmail(email);
    }

    private static Speaker speaker(ScheduleRepository schedule, String name) {
        var existing = schedule.speakers().stream().filter(s -> s.name().equalsIgnoreCase(name)).findFirst();
        if (existing.isPresent()) return existing.get();
        schedule.save(new Speaker(0, name));
        return schedule.speakers().stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow();
    }

    private static boolean occupied(ScheduleRepository schedule, LocalDateTime start, Speaker host, String room) {
        return schedule.events().stream().map(Event::data).anyMatch(d -> d.start().equals(start)
                && (d.speaker().equals(host) || d.venue().equals(room)));
    }
}
