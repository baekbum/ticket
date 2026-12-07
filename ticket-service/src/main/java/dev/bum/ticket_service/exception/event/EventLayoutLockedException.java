package dev.bum.ticket_service.exception.event;

public class EventLayoutLockedException extends RuntimeException {

    public EventLayoutLockedException(String message) {
        super(message);
    }
}
