import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Draws the report diagrams as SVG files in docs/paper. Run from the project folder:
 * {@code java docs/diagrams/Diagrams.java}. The diagrams are code so they stay in step with the classes
 * and tables; edit this file and run it again after a design change.
 */
class Diagrams {
    static final String INK = "#192b3a", LINE = "#254659", HEAD = "#e1edef", SOFT = "#f3f7f7";

    public static void main(String[] args) throws IOException {
        var out = Path.of(args.length > 0 ? args[0] : "docs/paper");
        Files.createDirectories(out);
        write(out.resolve("use.svg"), useCases());
        write(out.resolve("architecture.svg"), architecture());
        write(out.resolve("classes.svg"), domainClasses());
        write(out.resolve("layers.svg"), layerClasses());
        write(out.resolve("er.svg"), entities());
    }

    static void write(Path file, Svg svg) throws IOException {
        Files.writeString(file, svg.toString());
        System.out.println("Wrote " + file);
    }

    // ------------------------------------------------------------------ use cases

    static Svg useCases() {
        var s = new Svg(900, 690);
        s.actor(60, 120, "Participant");
        s.actor(60, 390, "Manager");
        s.actor(840, 300, "Administrator");
        String[] all = {"Register an account", "Sign in, change password", "Search and filter events", "Reserve a seat",
                "View or cancel own bookings", "Manage events of own type", "Search roster, cancel tickets",
                "View report, export CSV", "Manage accounts and roles", "Manage speakers and venues"};
        for (int i = 0; i < all.length; i++) s.useCase(450, 40 + i * 62, all[i]);
        for (int i = 0; i < 5; i++) s.edge(Svg.PLAIN, 86, 150, 296, 40 + i * 62);
        for (int i : new int[]{1, 5, 6, 7}) s.edge(Svg.PLAIN, 86, 420, 296, 40 + i * 62);
        for (int i : new int[]{1, 8, 9}) s.edge(Svg.PLAIN, 814, 330, 604, 40 + i * 62);
        s.edge(Svg.INHERIT, 840, 386, 840, 672, 20, 672, 20, 420, 44, 420);
        s.note(450, 664, "Administrator inherits every Manager use case, for all event types");
        return s;
    }

    // ------------------------------------------------------------------ architecture

    static Svg architecture() {
        var s = new Svg(900, 730);
        var root = s.box(4, 4, 230, "«composition root»", "ReservationApp", "opens SqliteDatabase", "builds Services");
        var ui = s.box(270, 4, 400, "«layer» ui, ui.page, ui.dialog", "JavaFX screens", "Workspace, LoginView, FxJobs",
                "ListPage<T> → 6 pages", "FormDialog<T> → 6 dialogs");
        var service = s.box(270, 210, 400, "«layer» service", "business rules",
                "AccountService, EventService, BookingService", "ReportService, SpeakerService, VenueService");
        var repo = s.box(270, 390, 400, "«layer» repository", "interfaces only",
                "AccountRepository, EventRepository", "BookingRepository, SpeakerRepository", "VenueRepository, *Query records");
        var db = s.box(270, 600, 400, "«layer» persistence", "SQLite through JDBC", "SqliteDatabase, Schema, Sqlite*Repository");
        s.box(706, 210, 190, "«package» model", "Event + 3 types", "User + 4 types", "Booking, Venue", "Speaker, notices");
        s.box(706, 440, 190, "«package» exception", "Reservation-", "  Exception + 4", "subclasses");
        s.note(801, 640, "used by every layer");
        s.edge(Svg.DEPEND, 470, ui.bottom(), 470, service.y);
        s.edge(Svg.DEPEND, 470, service.bottom(), 470, repo.y);
        s.edge(Svg.REALIZE, 470, db.y, 470, repo.bottom());
        s.edge(Svg.DEPEND, root.right(), 50, ui.x, 50);
        s.edge(Svg.DEPEND, 160, root.bottom(), 160, 280, service.x, 280);
        s.edge(Svg.DEPEND, 80, root.bottom(), 80, 660, db.x, 660);
        s.label(482, ui.bottom() + 24, "calls");
        s.label(482, service.bottom() + 24, "calls interfaces");
        s.label(482, repo.bottom() + 26, "implements");
        s.label(100, 650, "wires SQLite repositories");
        s.label(170, 270, "creates");
        return s;
    }

    // ------------------------------------------------------------------ domain classes

    static Svg domainClasses() {
        var s = new Svg(900, 1000);
        var details = s.box(4, 4, 262, "«record» Event.Details", "title, start, minutes", "capacity, cents",
                "overlaps(Details) : boolean");
        var event = s.box(312, 4, 300, "«abstract» Event", "- details : Details", "- sales : Sales",
                "+ price(Ticket) : int", "+ requireBookable()", "# studentPercent() : int",
                "+ bookingDeadline() : LocalDateTime", "+ recommendedArrival()");
        var kind = s.box(658, 4, 238, "«enum» Event.Kind", "WORKSHOP (max 30)", "LECTURE (max 300)",
                "CONCERT (max 2000)", "create(Details, Sales)");
        var venue = s.box(4, 190, 140, "«record» Venue", "name, seats");
        var speaker = s.box(160, 190, 106, "«record» Speaker", "name");
        var sales = s.box(658, 200, 238, "«record» Event.Sales", "booked, revenue");
        s.edge(Svg.COMPOSE, event.x, 50, details.right(), 50);
        s.edge(Svg.ASSOC, 74, details.bottom(), 74, venue.y);
        s.edge(Svg.ASSOC, 213, details.bottom(), 213, speaker.y);
        s.edge(Svg.COMPOSE, event.right(), 240, sales.x, 240);
        s.edge(Svg.DEPEND, kind.x, 60, event.right(), 60);
        int bar = 318;
        var workshop = s.box(312, 340, 190, "Workshop", "student 80 %", "closes start − 2 h");
        var lecture = s.box(512, 340, 190, "Lecture", "student 50 %", "closes start + 15 min");
        var concert = s.box(712, 340, 184, "Concert", "student 90 %", "closes at start");
        s.edge(Svg.PLAIN, 407, workshop.y, 407, bar, 804, bar, 804, concert.y);
        s.edge(Svg.PLAIN, 607, lecture.y, 607, bar);
        s.edge(Svg.INHERIT, 462, bar, 462, event.bottom());

        var booking = s.box(4, 340, 262, "«record» Booking", "reference() : ER-00042", "ticket, cents, bookedAt");
        s.edge(Svg.ASSOC, booking.right(), 380, 290, 380, 290, 200, event.x, 200);
        s.label(event.x - 66, 192, "1 event");

        int row = 520;
        var user = s.box(312, row, 300, "«abstract» User", "firstName, lastName, email, login",
                "+ role() : Role", "+ areas() : List<Area>", "+ canBook(), staff()", "+ manages(Kind) : boolean");
        s.edge(Svg.ASSOC, 200, booking.bottom(), 200, 580, user.x, 580);
        s.label(220, 572, "1 participant");
        var staff = s.box(160, row + 240, 250, "«abstract» Staff", "canBook() = false", "staff() = true");
        var participant = s.box(560, row + 240, 250, "Participant", "canBook() = true", "manages(any) = false");
        var admin = s.box(4, row + 380, 230, "Administrator", "manages(any) = true");
        var manager = s.box(260, row + 380, 250, "Manager", "- scope : Event.Kind", "manages(scope)");
        s.edge(Svg.PLAIN, 285, staff.y, 285, row + 216, 685, row + 216, 685, participant.y);
        s.edge(Svg.INHERIT, 462, row + 216, 462, user.bottom());
        s.edge(Svg.PLAIN, 119, admin.y, 119, row + 356, 385, row + 356, 385, manager.y);
        s.edge(Svg.INHERIT, 285, row + 356, 285, staff.bottom());
        return s;
    }

    // ------------------------------------------------------------------ layers

    static Svg layerClasses() {
        var s = new Svg(900, 1000);
        var services = s.box(312, 4, 280, "Services", "one set per workspace", "+ Report-, Speaker-, VenueService");
        var listener = s.box(616, 4, 280, "«interface» BookingListener", "onNotice(BookingNotice)", "audit log, sidebar banner");
        String[] names = {"AccountService", "EventService", "BookingService"};
        String[] notes = {"signedIn(), login()", "find(), save()", "reserve(), cancel()"};
        var serviceBoxes = new ArrayList<Box>();
        for (int i = 0; i < 3; i++) serviceBoxes.add(s.box(4 + i * 302, 170, 288, names[i], notes[i]));
        s.edge(Svg.PLAIN, 148, 170, 148, 150, 752, 150, 752, 170);
        s.edge(Svg.COMPOSE, 452, services.bottom(), 452, 170);
        s.edge(Svg.ASSOC, 860, 170, 860, listener.bottom());
        s.label(868, 162, "*");
        String[] repos = {"AccountRepository", "EventRepository", "BookingRepository"};
        var repoBoxes = new ArrayList<Box>();
        for (int i = 0; i < 3; i++) {
            repoBoxes.add(s.box(4 + i * 302, 320, 288, "«interface» " + repos[i], "find(…Query)", "save(), delete()"));
            s.edge(Svg.ASSOC, 148 + i * 302, serviceBoxes.get(i).bottom(), 148 + i * 302, 320);
        }
        String[] impls = {"SqliteAccountRepository", "SqliteEventRepository", "SqliteBookingRepository"};
        int implY = 540;
        for (int i = 0; i < 3; i++) {
            var impl = s.box(4 + i * 302, implY, 288, impls[i], "parameterized SQL");
            s.edge(Svg.REALIZE, 148 + i * 302, impl.y, 148 + i * 302, repoBoxes.get(i).bottom());
        }
        s.note(450, 518, "Speaker and Venue repositories follow the same pattern");
        var database = s.box(250, implY + 130, 400, "SqliteDatabase", "one connection, busy timeout", "Schema: 7 tables, triggers",
                "translate(SQLException)");
        s.edge(Svg.PLAIN, 148, implY + 82, 148, implY + 106, 752, implY + 106, 752, implY + 82);
        s.edge(Svg.ASSOC, 450, implY + 106, 450, database.y);
        s.box(4, 880, 280, "«abstract» ListPage<T>", "load(text, filter) : List<T>", "defineColumns()");
        s.box(310, 880, 280, "«abstract» FormDialog<T>", "fields(), prepare()", "succeeded(T)");
        s.box(616, 880, 280, "ReservationException", "Validation, AccessDenied", "Conflict, Storage");
        s.note(144, 870, "6 pages extend it");
        s.note(450, 870, "6 dialogs extend it");
        s.note(756, 870, "4 subclasses");
        return s;
    }

    // ------------------------------------------------------------------ entity relationships

    static Svg entities() {
        var s = new Svg(900, 720);
        var types = s.box(4, 4, 250, "event_types", "PK  code", "      max_capacity");
        var users = s.box(4, 186, 250, "users", "PK  id", "      first_name, last_name", "UQ  email", "UQ  login (NULL = admin)",
                "      password_hash", "      role  CHECK", "FK  scope → event_types");
        var events = s.box(325, 104, 250, "events", "PK  id", "      title", "FK  kind → event_types", "FK  venue_id → venues",
                "FK  speaker_id → speakers", "      start, minutes", "      capacity, cents");
        var venues = s.box(646, 104, 250, "venues", "PK  id", "UQ  name", "      seats  1–5000");
        var speakers = s.box(646, 290, 250, "speakers", "PK  id", "UQ  name");
        var tickets = s.box(646, 470, 250, "ticket_types", "PK  code");
        var bookings = s.box(325, 470, 250, "bookings", "PK  id", "FK  participant_id → users", "FK  event_id → events",
                "FK  ticket → ticket_types", "      price, booked_at", "UQ  (event_id, participant_id)");
        s.edge(Svg.PLAIN, types.right(), 40, 290, 40, 290, 190, events.x, 190);
        s.cardinality(types.right() + 4, 34, "1", events.x - 18, 184, "*");
        s.edge(Svg.PLAIN, 129, types.bottom(), 129, users.y);
        s.cardinality(137, types.bottom() + 20, "0..1", 137, users.y - 6, "*");
        s.edge(Svg.PLAIN, venues.x, 160, events.right(), 160);
        s.cardinality(venues.x - 16, 154, "1", events.right() + 6, 154, "*");
        s.edge(Svg.PLAIN, speakers.x, 330, 610, 330, 610, 250, events.right(), 250);
        s.cardinality(speakers.x - 16, 324, "1", events.right() + 6, 244, "*");
        s.edge(Svg.PLAIN, 450, events.bottom(), 450, bookings.y);
        s.cardinality(458, events.bottom() + 20, "1", 458, bookings.y - 6, "*");
        s.edge(Svg.PLAIN, users.right(), 380, 290, 380, 290, 560, bookings.x, 560);
        s.cardinality(users.right() + 6, 374, "1", bookings.x - 18, 554, "*");
        s.edge(Svg.PLAIN, tickets.x, 510, bookings.right(), 510);
        s.cardinality(tickets.x - 16, 504, "1", bookings.right() + 6, 504, "*");
        s.label(4, 700, "users.one_administrator: UNIQUE index on role WHERE role = 'ADMINISTRATOR'");
        return s;
    }

    // ------------------------------------------------------------------ drawing primitives

    record Box(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
    }

    static final class Svg {
        static final int PLAIN = 0, ASSOC = 1, INHERIT = 2, REALIZE = 3, DEPEND = 4, COMPOSE = 5;
        private final int width, height;
        private final List<String> shapes = new ArrayList<>();
        private final List<String> lines = new ArrayList<>();

        Svg(int width, int height) {
            this.width = width;
            this.height = height;
        }

        /** A class box. A title starting with «…» is split into a stereotype line and a bold name. */
        Box box(int x, int y, int w, String title, String... body) {
            String stereotype = null, name = title;
            if (title.startsWith("«")) {
                int end = title.indexOf('»');
                stereotype = title.substring(0, end + 1);
                name = title.substring(end + 1).strip();
            }
            int head = stereotype == null ? 36 : 54;
            int h = head + body.length * 26 + (body.length == 0 ? 0 : 10);
            shapes.add(rect(x, y, w, h, "white") + rect(x + 1, y + 1, w - 2, head, HEAD));
            if (stereotype != null) shapes.add(text(x + w / 2, y + 22, stereotype, "middle", "italic", 15));
            shapes.add(text(x + w / 2, y + head - 11, name, "middle", "bold", 18));
            for (int i = 0; i < body.length; i++) shapes.add(text(x + 12, y + head + 26 + i * 26 - 2, body[i], "start", "normal", 17));
            if (body.length > 0) lines.add(path("M" + x + " " + (y + head) + " H" + (x + w), "none", false));
            return new Box(x, y, w, h);
        }

        void useCase(int cx, int cy, String text) {
            shapes.add("<ellipse cx=\"" + cx + "\" cy=\"" + cy + "\" rx=\"154\" ry=\"25\" fill=\"" + SOFT
                    + "\" stroke=\"" + LINE + "\" stroke-width=\"2\"/>");
            shapes.add(text(cx, cy + 6, text, "middle", "normal", 17));
        }

        void actor(int x, int y, String name) {
            shapes.add("<circle cx=\"" + x + "\" cy=\"" + y + "\" r=\"11\" fill=\"white\" stroke=\"" + LINE + "\" stroke-width=\"2\"/>");
            lines.add(path("M" + x + " " + (y + 11) + " v27 m-18 -16 h36 m-18 16 l-16 15 m16 -15 l16 15", "none", false));
            shapes.add(text(x, y + 76, name, "middle", "bold", 17));
        }

        void note(int x, int y, String text) { shapes.add(text(x, y, text, "middle", "italic", 15)); }

        void label(int x, int y, String text) { if (!text.isEmpty()) shapes.add(text(x, y, text, "start", "normal", 15)); }

        void cardinality(int x1, int y1, String a, int x2, int y2, String b) {
            shapes.add(text(x1, y1, a, "start", "bold", 15));
            shapes.add(text(x2, y2, b, "start", "bold", 15));
        }

        /** A connector through the given points; the end decoration depends on the type. */
        void edge(int type, int... p) {
            var d = new StringBuilder("M" + p[0] + " " + p[1]);
            for (int i = 2; i < p.length; i += 2) d.append(" L").append(p[i]).append(' ').append(p[i + 1]);
            lines.add(path(d.toString(), "none", type == REALIZE || type == DEPEND));
            int n = p.length;
            double angle = Math.atan2(p[n - 1] - p[n - 3], p[n - 2] - p[n - 4]);
            int ex = p[n - 2], ey = p[n - 1];
            switch (type) {
                case ASSOC, DEPEND -> lines.add(path(head(ex, ey, angle, 12, 7, false), "none", false));
                case INHERIT, REALIZE -> lines.add(path(head(ex, ey, angle, 16, 9, true), "white", false));
                case COMPOSE -> {
                    double back = Math.atan2(p[1] - p[3], p[0] - p[2]);
                    lines.add(path(diamond(p[0], p[1], back), LINE, false));
                }
                default -> { }
            }
        }

        private static String head(int x, int y, double a, int length, int half, boolean closed) {
            double bx = x - length * Math.cos(a), by = y - length * Math.sin(a);
            double lx = bx + half * Math.sin(a), ly = by - half * Math.cos(a);
            double rx = bx - half * Math.sin(a), ry = by + half * Math.cos(a);
            return "M%.1f %.1f L%d %d L%.1f %.1f%s".formatted(lx, ly, x, y, rx, ry, closed ? " Z" : "");
        }

        private static String diamond(int x, int y, double a) {
            double mx = x - 12 * Math.cos(a), my = y - 12 * Math.sin(a);
            double fx = x - 24 * Math.cos(a), fy = y - 24 * Math.sin(a);
            return "M%d %d L%.1f %.1f L%.1f %.1f L%.1f %.1f Z".formatted(x, y, mx + 7 * Math.sin(a), my - 7 * Math.cos(a),
                    fx, fy, mx - 7 * Math.sin(a), my + 7 * Math.cos(a));
        }

        private static String rect(int x, int y, int w, int h, String fill) {
            return "<rect x=\"" + x + "\" y=\"" + y + "\" width=\"" + w + "\" height=\"" + h + "\" fill=\"" + fill
                    + "\"" + (fill.equals("white") ? " stroke=\"" + LINE + "\" stroke-width=\"2\"" : "") + "/>";
        }

        private static String text(int x, int y, String text, String anchor, String style, int size) {
            String weight = style.equals("bold") ? " font-weight=\"bold\"" : "";
            String italic = style.equals("italic") ? " font-style=\"italic\"" : "";
            return "<text x=\"" + x + "\" y=\"" + y + "\" text-anchor=\"" + anchor + "\" font-size=\"" + size + "\""
                    + weight + italic + ">" + text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</text>";
        }

        private static String path(String d, String fill, boolean dashed) {
            return "<path d=\"" + d + "\" stroke=\"" + LINE + "\" stroke-width=\"2\" fill=\"" + fill + "\""
                    + (dashed ? " stroke-dasharray=\"7 4\"" : "") + "/>";
        }

        @Override public String toString() {
            return "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"" + width + "\" height=\"" + height
                    + "\" viewBox=\"0 0 " + width + " " + height + "\"><g font-family=\"Arial\" fill=\"" + INK + "\">\n"
                    + String.join("\n", shapes) + "\n" + String.join("\n", lines) + "\n</g></svg>\n";
        }
    }
}
