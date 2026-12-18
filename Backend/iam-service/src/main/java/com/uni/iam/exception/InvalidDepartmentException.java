package com.uni.iam.exception;

/** Thrown when the requested department is not valid for this user. Maps to 400. */
public class InvalidDepartmentException extends RuntimeException {

    public InvalidDepartmentException(String message) {
        super(message);
    }
}
