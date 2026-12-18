package com.unisystem.academic_core_service.domain.exceptions;

/** Thrown when a student tries to enroll in a course that has no free seats. Maps to 409. */
public class CourseFullException extends RuntimeException {

    public CourseFullException() {
        super("Course is full");
    }
}
