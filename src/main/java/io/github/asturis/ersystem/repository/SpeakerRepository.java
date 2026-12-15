package io.github.asturis.ersystem.repository;

import io.github.asturis.ersystem.model.Speaker;
import java.util.List;

/** Storage contract for speakers and performers. */
public interface SpeakerRepository {
    /** @return speakers whose name contains the text, ignoring case, sorted by name. */
    List<Speaker> find(String text);

    /** Inserts (id 0) or renames a speaker. Names are unique, ignoring case. @return the id */
    int save(Speaker speaker);

    /** Deletes a speaker who presents no events. */
    void delete(Speaker speaker);
}
