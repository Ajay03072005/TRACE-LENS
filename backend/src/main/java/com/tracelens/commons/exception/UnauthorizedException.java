package com.tracelens.commons.exception;

/**
 * Thrown when authentication fails or a presented token is invalid, expired, or revoked.
 */
public class UnauthorizedException extends BaseException {

    public UnauthorizedException(String message) {
        super(ErrorCode.UNAUTHORIZED, message);
    }

    public UnauthorizedException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
