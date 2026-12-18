package com.uni.iam.exception;

/** Thrown when academic-core cannot be reached for a lookup we must not guess. Maps to 503. */
public class AcademicServiceUnavailableException extends RuntimeException {

    public AcademicServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
