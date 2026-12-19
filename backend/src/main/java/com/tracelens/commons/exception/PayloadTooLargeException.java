package com.tracelens.commons.exception;

/**
 * Thrown when an ingestion payload exceeds maximum allowed batch size or byte size.
 */
public class PayloadTooLargeException extends BaseException {

    public PayloadTooLargeException(String message) {
        super(ErrorCode.PAYLOAD_TOO_LARGE, message);
    }
}
