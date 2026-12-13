package com.tracelens.commons.exception;

/**
 * Thrown when an authenticated principal lacks permission or tenant ownership for a resource.
 */
public class ForbiddenException extends BaseException {

    public ForbiddenException(String message) {
        super(ErrorCode.FORBIDDEN, message);
    }

    public ForbiddenException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
