package io.github.asturis.ersystem.service;

import io.github.asturis.ersystem.repository.Repositories;

/**
 * The services of one workspace. They share one {@link AccountService}, so they all see the same
 * signed-in account. They receive only repository interfaces (dependency inversion).
 */
public final class Services {
    public final AccountService accounts;
    public final SpeakerService speakers;
    public final VenueService venues;
    public final EventService events;
    public final BookingService bookings;
    public final ReportService reports;

    public Services(Repositories repositories) {
        accounts = new AccountService(repositories.accounts());
        speakers = new SpeakerService(accounts, repositories.speakers());
        venues = new VenueService(accounts, repositories.venues());
        events = new EventService(accounts, repositories.events());
        bookings = new BookingService(accounts, repositories.bookings());
        reports = new ReportService(accounts, repositories.events());
    }
}
