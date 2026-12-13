package com.tracelens.commons.exception;

/**
 * Thrown when an authentication endpoint exceeds the configured rate limit.
 */
public class RateLimitExceededException extends BaseException {

    public RateLimitExceededException(String message) {
        super(ErrorCode.TOO_MANY_REQUESTS, message);
    }
}
