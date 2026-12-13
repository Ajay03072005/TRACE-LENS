package com.tracelens.commons.exception;

/**
 * Thrown when an operation conflicts with existing state or unique constraints.
 */
public class ConflictException extends BaseException {

    public ConflictException(String message) {
        super(ErrorCode.CONFLICT, message);
    }
}
