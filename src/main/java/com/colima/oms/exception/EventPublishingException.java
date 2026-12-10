package com.colima.oms.exception;

public class EventPublishingException extends RuntimeException {

    public EventPublishingException(Throwable cause) {
        super("The event could not be published", cause);
    }
}
