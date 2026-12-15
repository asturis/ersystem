package io.github.asturis.ersystem.service;

import io.github.asturis.ersystem.model.Venue;
import io.github.asturis.ersystem.repository.VenueRepository;
import java.util.List;

/** Venue directory: staff may read it for the event editor, only the administrator changes it. */
public final class VenueService {
    private final AccountService accounts;
    private final VenueRepository venues;

    public VenueService(AccountService accounts, VenueRepository venues) {
        this.accounts = accounts;
        this.venues = venues;
    }

    public List<Venue> find(String text) {
        accounts.requireStaff();
        return venues.find(text == null ? "" : text.strip());
    }

    public void save(Venue venue) {
        accounts.requireAdmin();
        venues.save(venue);
    }

    public void delete(Venue venue) {
        accounts.requireAdmin();
        venues.delete(venue);
    }
}
