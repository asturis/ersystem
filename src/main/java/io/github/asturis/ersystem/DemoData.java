package io.github.asturis.ersystem;

import java.time.LocalDate;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import static io.github.asturis.ersystem.Event.Kind.*;

/** Disposable sample program. Credentials exist only for the lifetime of a demo. */
final class DemoData {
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

    static void populate(SqliteRepository db, Keys keys) {
        var guests = new ArrayList<User>();
        for (String name : List.of("Ivy King", "Leo Martin", "Marta Green", "Rosa Bell", "Finn Moore",
                "Kai Chen", "Alma Hill", "Omar Ali", "Tomas West", "Eva Fox", "Zoe Reed", "Luke Stone")) {
            User user = db.demoParticipant(name, "guest" + name.replace(" ", "").toLowerCase(java.util.Locale.ROOT)
                    + "@example.com");
            if (user != null) guests.add(user);
        }
        var sam = db.authenticate("sam", keys.participant());
        var today = LocalDate.now();
        for (Session session : PROGRAM) {
            var host = db.speakers().stream().filter(s -> s.name().equalsIgnoreCase(session.host())).findFirst()
                    .orElseGet(() -> {
                        db.save(new Speaker(0, session.host()));
                        return db.speakers().stream().filter(s -> s.name().equals(session.host())).findFirst().orElseThrow();
                    });
            var start = today.plusDays(session.day()).atTime(session.hour(), 0);
            boolean conflict = db.events().stream().map(e -> e.data()).anyMatch(d -> d.start().equals(start)
                    && (d.speaker().equals(host) || d.venue().equals(session.room())));
            if (conflict) continue;
            db.save(session.kind().create(new Event.Details(0, session.title(), session.room(), start,
                    host, session.seats(), session.cents(), 0, 0)));
            Event event = db.events().stream().filter(e -> e.data().start().equals(start)
                    && e.data().speaker().equals(host)).findFirst().orElseThrow();
            for (int i = 0; i < Math.min(guests.size(), session.guests()); i++) {
                User guest = guests.get((i + session.day()) % guests.size());
                db.reserve(guest, event, i % 3 == 0 ? Event.Ticket.Student : Event.Ticket.Standard);
            }
            if (session.sam() && sam != null)
                db.reserve(sam, event, session.kind() == Workshop ? Event.Ticket.Student : Event.Ticket.Standard);
        }
    }
}
