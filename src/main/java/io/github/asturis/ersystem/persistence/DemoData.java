package io.github.asturis.ersystem.persistence;

import io.github.asturis.ersystem.model.*;
import io.github.asturis.ersystem.repository.Repositories;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static io.github.asturis.ersystem.model.Event.Kind.*;

/**
 * Sample programme for the demo workspace: 34 events (6 already held), 21 speakers, 16 venues, 41 accounts
 * and 521 bookings, so every page, filter and report has something to show.
 * Runs inside the transaction that creates a new database, so a failure leaves no samples behind.
 * The passwords are random and live only as long as the demo.
 */
public final class DemoData {
    private DemoData() {}

    /** Random demo passwords, generated once per application start. */
    public record Keys(String admin, String manager, String participant) {
        public static Keys generate() {
            return new Keys(UUID.randomUUID().toString(), UUID.randomUUID().toString(), UUID.randomUUID().toString());
        }
    }

    private record Session(Event.Kind kind, String title, String host, String room, int day, int hour,
                           int seats, int cents, int guests, boolean sam) {}

    private static final Map<String, Integer> ROOMS = Map.ofEntries(
            Map.entry("Art Lab", 20), Map.entry("Main Hall", 300), Map.entry("Glass House", 500),
            Map.entry("Forum", 60), Map.entry("Clay Studio", 10), Map.entry("Jazz Club", 80),
            Map.entry("Paper Lab", 14), Map.entry("Gallery", 50), Map.entry("Chapel", 40),
            Map.entry("Darkroom", 10), Map.entry("Courtyard", 150), Map.entry("Lecture Theatre A", 200),
            Map.entry("Studio 2", 25), Map.entry("Open Air Stage", 1500), Map.entry("Library Hall", 120),
            Map.entry("Workshop Room", 30));

    private static final List<Session> PROGRAMME = List.of(
            new Session(WORKSHOP, "Printmaking studio", "Jonas Petrauskas", "Art Lab", 3, 16, 16, 2500, 0, false),
            new Session(LECTURE, "The living city", "Ada Brooks", "Forum", 4, 17, 24, 0, 9, true),
            new Session(WORKSHOP, "Wheel throwing", "Lina Petra", "Clay Studio", 5, 11, 8, 3200, 8, false),
            new Session(LECTURE, "Cities after dark", "Mila Woods", "Main Hall", 6, 18, 120, 1000, 0, false),
            new Session(CONCERT, "Midnight jazz", "Blue Trio", "Jazz Club", 7, 20, 32, 2250, 12, true),
            new Session(WORKSHOP, "Bookbinding", "Noah Park", "Paper Lab", 8, 14, 12, 1895, 11, false),
            new Session(CONCERT, "Strings at sunset", "North Quartet", "Glass House", 9, 20, 400, 3500, 0, false),
            new Session(LECTURE, "Ocean archives", "Nia Santos", "Gallery", 10, 16, 40, 1250, 6, false),
            new Session(CONCERT, "Piano nocturnes", "Ema Silva", "Chapel", 11, 19, 18, 2900, 10, false),
            new Session(WORKSHOP, "Film photography", "Theo Lane", "Darkroom", 12, 10, 10, 2750, 6, true),
            new Session(LECTURE, "Design for all", "Ada Brooks", "Forum", 13, 18, 50, 900, 5, false),
            new Session(CONCERT, "Folk sessions", "River Duo", "Courtyard", 15, 19, 60, 1600, 8, false),
            // Already held: visible to staff and in the report, closed for booking.
            new Session(LECTURE, "Opening keynote: cities of tomorrow", "Ada Brooks", "Lecture Theatre A", -21, 10, 200, 0, 30, true),
            new Session(WORKSHOP, "Watercolour basics", "Sofia Lind", "Studio 2", -18, 14, 12, 2200, 12, false),
            new Session(CONCERT, "Winter brass", "The Brass Five", "Courtyard", -14, 19, 150, 1800, 28, true),
            new Session(LECTURE, "History of print", "Hugo Brandt", "Library Hall", -10, 17, 80, 800, 22, false),
            new Session(WORKSHOP, "Intro to pottery", "Lina Petra", "Clay Studio", -7, 11, 8, 3000, 7, true),
            new Session(CONCERT, "Choir at the chapel", "Aurora Choir", "Chapel", -3, 18, 40, 1500, 25, false),
            // Later this season: sold out, nearly full, free, empty and large events of every type.
            new Session(WORKSHOP, "Screen printing", "Jonas Petrauskas", "Art Lab", 16, 10, 20, 2800, 14, false),
            new Session(LECTURE, "Data and democracy", "Priya Shah", "Lecture Theatre A", 17, 18, 200, 1200, 34, true),
            new Session(CONCERT, "Summer orchestra gala", "North Quartet", "Glass House", 18, 19, 450, 4500, 36, false),
            new Session(WORKSHOP, "Calligraphy", "Kira Novak", "Workshop Room", 19, 15, 16, 2100, 16, false),
            new Session(LECTURE, "Sound of the city", "Marco Rossi", "Forum", 20, 18, 60, 0, 18, false),
            new Session(CONCERT, "Open air festival", "River Duo", "Open Air Stage", 22, 16, 1500, 3900, 35, true),
            new Session(WORKSHOP, "Linocut for beginners", "Jonas Petrauskas", "Studio 2", 23, 10, 10, 2400, 8, true),
            new Session(LECTURE, "Archaeology of everyday life", "Elena Costa", "Library Hall", 24, 17, 120, 1100, 12, false),
            new Session(CONCERT, "Jazz standards night", "Blue Trio", "Jazz Club", 26, 21, 80, 2600, 31, false),
            new Session(WORKSHOP, "Bookbinding II", "Noah Park", "Paper Lab", 27, 14, 14, 2100, 3, false),
            new Session(LECTURE, "Light and colour", "Owen Price", "Gallery", 29, 16, 50, 950, 0, false),
            new Session(CONCERT, "Piano duets", "Ema Silva", "Chapel", 31, 19, 40, 2700, 20, false),
            new Session(WORKSHOP, "Bread baking", "Ben Okafor", "Workshop Room", 33, 9, 24, 1500, 20, false),
            new Session(LECTURE, "Climate futures", "Priya Shah", "Main Hall", 35, 18, 300, 0, 36, false),
            new Session(WORKSHOP, "Night photography walk", "Theo Lane", "Darkroom", 38, 20, 10, 3100, 4, false),
            new Session(CONCERT, "New year chamber concert", "North Quartet", "Glass House", 40, 20, 500, 5000, 26, false));

    private static final List<String> GUESTS = List.of("Ivy King", "Leo Martin", "Marta Green", "Rosa Bell",
            "Finn Moore", "Kai Chen", "Alma Hill", "Omar Ali", "Tomas West", "Eva Fox", "Zoe Reed", "Luke Stone",
            "Nora Hayes", "Ethan Cole", "Lucia Moreno", "Jonas Berg", "Amara Obi", "Felix Wagner", "Hana Sato",
            "Mateo Silva", "Ingrid Dahl", "Samir Haddad", "Clara Weiss", "Viktor Ivanov", "Maya Patel", "Oskar Nilsson",
            "Leila Karimi", "Rafael Duarte", "Greta Vogel", "Ibrahim Musa", "Anya Petrova", "Daniel Kim", "Elsa Lund",
            "Tariq Aziz", "Julia Novak", "Milo Grant");

    static void populate(Repositories data, Keys keys) {
        var accounts = data.accounts();
        accounts.createAdmin("admin@example.com", keys.admin());
        int samId = accounts.save(new Participant(0, "Sam", "Lee", "sam@example.com", "sam"), keys.participant());
        accounts.save(new Manager(0, "Morgan", "Vale", "manager@example.com", "morgan", WORKSHOP), keys.manager());
        User sam = accounts.findById(samId).orElseThrow();
        List<User> guests = new ArrayList<>();
        for (String name : GUESTS) {
            String[] parts = name.split(" ");
            String login = parts[0].toLowerCase(java.util.Locale.ROOT);
            int id = accounts.save(new Participant(0, parts[0], parts[1], login + "." + parts[1].toLowerCase(java.util.Locale.ROOT)
                    + "@example.com", login), UUID.randomUUID().toString());
            guests.add(accounts.findById(id).orElseThrow());
        }
        accounts.save(new Manager(0, "Laura", "Kent", "lectures@example.com", "laura", LECTURE), UUID.randomUUID().toString());
        accounts.save(new Manager(0, "Diego", "Ruiz", "concerts@example.com", "diego", CONCERT), UUID.randomUUID().toString());
        Map<String, Speaker> speakers = new HashMap<>();
        Map<String, Venue> venues = new HashMap<>();
        var today = LocalDate.now();
        for (Session session : PROGRAMME) {
            var host = speakers.computeIfAbsent(session.host(), name -> new Speaker(data.speakers().save(new Speaker(0, name)), name));
            var room = venues.computeIfAbsent(session.room(),
                    name -> new Venue(data.venues().save(new Venue(0, name, ROOMS.get(name))), name, ROOMS.get(name)));
            var details = new Event.Details(0, session.title(), room, today.plusDays(session.day()).atTime(session.hour(), 0),
                    60, host, session.seats(), session.cents());
            int id = data.events().save(session.kind().create(details));
            Event event = data.events().findById(id).orElseThrow();
            for (int i = 0; i < session.guests(); i++) {
                User guest = guests.get(Math.floorMod(i + session.day(), guests.size()));
                data.bookings().reserve(guest, event, i % 3 == 0 ? Event.Ticket.STUDENT : Event.Ticket.STANDARD);
            }
            if (session.sam())
                data.bookings().reserve(sam, event, session.kind() == WORKSHOP ? Event.Ticket.STUDENT : Event.Ticket.STANDARD);
        }
    }
}
