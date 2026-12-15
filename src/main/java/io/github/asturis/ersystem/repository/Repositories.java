package io.github.asturis.ersystem.repository;

/** The set of storage implementations handed to the services by the composition root. */
public record Repositories(AccountRepository accounts, SpeakerRepository speakers, VenueRepository venues,
                           EventRepository events, BookingRepository bookings) {
}
