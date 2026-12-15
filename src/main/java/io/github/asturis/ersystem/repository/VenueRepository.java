package io.github.asturis.ersystem.repository;

import io.github.asturis.ersystem.model.Venue;
import java.util.List;

/** Storage contract for venues. */
public interface VenueRepository {
    /** @return venues whose name contains the text, ignoring case, sorted by name. */
    List<Venue> find(String text);

    /** Inserts (id 0) or updates a venue. Fewer seats than a scheduled event needs are refused. @return the id */
    int save(Venue venue);

    /** Deletes a venue that hosts no events. */
    void delete(Venue venue);
}
