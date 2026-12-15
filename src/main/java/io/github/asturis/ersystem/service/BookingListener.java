package io.github.asturis.ersystem.service;

import io.github.asturis.ersystem.model.BookingNotice;

/** Observer of booking status changes. Called on the storage thread after the write succeeded. */
@FunctionalInterface
public interface BookingListener {
    void onNotice(BookingNotice notice);
}
