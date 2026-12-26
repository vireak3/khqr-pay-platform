package com.khqrpay.common.khqr;

/** Thrown when a KHQR request or payload is invalid. */
public class KhqrValidationException extends IllegalArgumentException {

    public KhqrValidationException(String message) {
        super(message);
    }
}
