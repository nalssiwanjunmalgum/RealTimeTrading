package com.example.trading.infrastructure.outbox;

public class RetryableOutboxPublishException extends RuntimeException {

    public RetryableOutboxPublishException(String message, Throwable cause) {
        super(message, cause);
    }
}

