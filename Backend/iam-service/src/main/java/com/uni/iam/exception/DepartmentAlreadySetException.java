package com.uni.iam.exception;

/** Thrown when a teacher tries to change a department they already chose. Maps to 403. */
public class DepartmentAlreadySetException extends RuntimeException {

    public DepartmentAlreadySetException() {
        super("You cannot update your department. Please communicate with the admin.");
    }
}
