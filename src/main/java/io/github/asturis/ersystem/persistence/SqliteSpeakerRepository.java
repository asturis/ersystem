package io.github.asturis.ersystem.persistence;

import io.github.asturis.ersystem.exception.ConflictException;
import io.github.asturis.ersystem.model.Speaker;
import io.github.asturis.ersystem.repository.SpeakerRepository;
import java.util.List;

/** Stores speakers and performers in the {@code speakers} table. */
final class SqliteSpeakerRepository implements SpeakerRepository {
    private final SqliteDatabase db;

    SqliteSpeakerRepository(SqliteDatabase db) { this.db = db; }

    @Override public List<Speaker> find(String text) {
        return db.query("SELECT id, name FROM speakers WHERE name LIKE ? ESCAPE '\\' ORDER BY name",
                row -> new Speaker(row.getInt("id"), row.getString("name")), SqliteDatabase.contains(text));
    }

    @Override public int save(Speaker speaker) {
        if (!db.query("SELECT 1 FROM speakers WHERE name = ? AND id <> ?", row -> true, speaker.name(), speaker.id()).isEmpty())
            throw new ConflictException("A speaker with this name already exists.");
        if (speaker.id() == 0) return db.insert("INSERT INTO speakers(name) VALUES(?)", speaker.name());
        if (db.update("UPDATE speakers SET name = ? WHERE id = ?", speaker.name(), speaker.id()) != 1)
            throw new ConflictException("This speaker no longer exists.");
        return speaker.id();
    }

    @Override public void delete(Speaker speaker) {
        int events = db.query("SELECT count(*) FROM events WHERE speaker_id = ?", row -> row.getInt(1), speaker.id()).getFirst();
        if (events > 0)
            throw new ConflictException(speaker.name() + " presents " + events + " event(s). Reassign or delete them first.");
        db.update("DELETE FROM speakers WHERE id = ?", speaker.id());
    }
}
