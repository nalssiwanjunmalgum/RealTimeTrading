package com.example.trading.infrastructure.outbox;

public class FatalOutboxPublishException extends RuntimeException {

    public FatalOutboxPublishException(String message, Throwable cause) {
        super(message, cause);
    }
}

