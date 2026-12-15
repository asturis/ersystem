package io.github.asturis.ersystem.service;

import io.github.asturis.ersystem.model.Speaker;
import io.github.asturis.ersystem.repository.SpeakerRepository;
import java.util.List;

/** Speaker directory: staff may read it for the event editor, only the administrator changes it. */
public final class SpeakerService {
    private final AccountService accounts;
    private final SpeakerRepository speakers;

    public SpeakerService(AccountService accounts, SpeakerRepository speakers) {
        this.accounts = accounts;
        this.speakers = speakers;
    }

    public List<Speaker> find(String text) {
        accounts.requireStaff();
        return speakers.find(text == null ? "" : text.strip());
    }

    public void save(Speaker speaker) {
        accounts.requireAdmin();
        speakers.save(speaker);
    }

    public void delete(Speaker speaker) {
        accounts.requireAdmin();
        speakers.delete(speaker);
    }
}
