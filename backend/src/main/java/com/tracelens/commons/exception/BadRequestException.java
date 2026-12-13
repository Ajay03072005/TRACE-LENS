package com.tracelens.commons.exception;

/**
 * Thrown when request parameters or state fail business validation.
 */
public class BadRequestException extends BaseException {

    public BadRequestException(String message) {
        super(ErrorCode.BAD_REQUEST, message);
    }
}
