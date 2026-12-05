package com.colima.oms.exception;

// Retrying cannot fix the message, so it goes to the dead letter topic
public class InvalidCommandException extends RuntimeException {

    public InvalidCommandException(String message) {
        super(message);
    }

    public InvalidCommandException(String message, Throwable cause) {
        super(message, cause);
    }
}
