package io.github.asturis.ersystem.persistence;

import io.github.asturis.ersystem.exception.ConflictException;
import io.github.asturis.ersystem.model.Venue;
import io.github.asturis.ersystem.repository.VenueRepository;
import java.util.List;

/** Stores rooms and stages in the {@code venues} table. */
final class SqliteVenueRepository implements VenueRepository {
    private final SqliteDatabase db;

    SqliteVenueRepository(SqliteDatabase db) { this.db = db; }

    @Override public List<Venue> find(String text) {
        return db.query("SELECT id, name, seats FROM venues WHERE name LIKE ? ESCAPE '\\' ORDER BY name",
                row -> new Venue(row.getInt("id"), row.getString("name"), row.getInt("seats")),
                SqliteDatabase.contains(text));
    }

    @Override public int save(Venue venue) {
        if (!db.query("SELECT 1 FROM venues WHERE name = ? AND id <> ?", row -> true, venue.name(), venue.id()).isEmpty())
            throw new ConflictException("A venue with this name already exists.");
        if (venue.id() == 0)
            return db.insert("INSERT INTO venues(name, seats) VALUES(?, ?)", venue.name(), venue.seats());
        if (db.update("UPDATE venues SET name = ?, seats = ? WHERE id = ?", venue.name(), venue.seats(), venue.id()) != 1)
            throw new ConflictException("This venue no longer exists.");
        return venue.id();
    }

    @Override public void delete(Venue venue) {
        int events = db.query("SELECT count(*) FROM events WHERE venue_id = ?", row -> row.getInt(1), venue.id()).getFirst();
        if (events > 0)
            throw new ConflictException(venue.name() + " hosts " + events + " event(s). Move or delete them first.");
        db.update("DELETE FROM venues WHERE id = ?", venue.id());
    }
}
