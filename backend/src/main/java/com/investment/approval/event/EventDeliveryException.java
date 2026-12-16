package com.investment.approval.event;

/** A publish attempt failed or its outcome is uncertain; the event must remain pending. */
public class EventDeliveryException extends RuntimeException {
    public EventDeliveryException(String message) {
        super(message);
    }

    public EventDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
