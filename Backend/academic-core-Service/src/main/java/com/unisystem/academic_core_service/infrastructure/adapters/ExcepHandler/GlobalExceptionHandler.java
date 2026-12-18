package com.unisystem.academic_core_service.infrastructure.adapters.ExcepHandler;

import com.unisystem.academic_core_service.domain.exceptions.AlreadyEnrolledException;
import com.unisystem.academic_core_service.domain.exceptions.AwsError;
import com.unisystem.academic_core_service.domain.exceptions.CourseFullException;
import com.unisystem.academic_core_service.domain.exceptions.CourseNotFoundException;
import com.unisystem.academic_core_service.domain.exceptions.DuplicateCourseException;
import com.unisystem.academic_core_service.domain.exceptions.InvalidEnrollmentException;
import com.unisystem.academic_core_service.domain.exceptions.InvalidPrerequisiteException;
import com.unisystem.academic_core_service.domain.exceptions.PrerequisiteNotMetException;
import com.unisystem.academic_core_service.domain.exceptions.InvalidUserRoleException;
import com.unisystem.academic_core_service.domain.exceptions.UserSnapshotNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.ErrorResponse;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // ─── 409 Conflict ──────────────────────────────────────────────────────────

    @ExceptionHandler(AlreadyEnrolledException.class)
    public ResponseEntity<Map<String, Object>> handleAlreadyEnrolled(AlreadyEnrolledException ex) {
        return buildError(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(CourseFullException.class)
    public ResponseEntity<Map<String, Object>> handleCourseFull(CourseFullException ex) {
        return buildError(HttpStatus.CONFLICT, ex.getMessage());
    }

    // Unique / FK constraint hit in the database (e.g. a duplicate row from a race)
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getMessage());
        return buildError(HttpStatus.CONFLICT, "The request conflicts with existing data");
    }

    @ExceptionHandler(DuplicateCourseException.class)
    public ResponseEntity<Map<String, Object>> handleDuplicateCourse(DuplicateCourseException ex) {
        return buildError(HttpStatus.CONFLICT, ex.getMessage());
    }

    // ─── 404 Not Found ─────────────────────────────────────────────────────────

    @ExceptionHandler(CourseNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleCourseNotFound(CourseNotFoundException ex) {
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(UserSnapshotNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleUserNotFound(UserSnapshotNotFoundException ex) {
        return buildError(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    // ─── 400 Bad Request ───────────────────────────────────────────────────────

    @ExceptionHandler(InvalidEnrollmentException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidEnrollment(InvalidEnrollmentException ex) {
        return buildError(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler({InvalidPrerequisiteException.class, InvalidUserRoleException.class})
    public ResponseEntity<Map<String, Object>> handleDomainValidation(RuntimeException ex) {
        return buildError(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(PrerequisiteNotMetException.class)
    public ResponseEntity<Map<String, Object>> handlePrerequisitesNotMet(PrerequisiteNotMetException ex) {
        Map<String, Object> body = errorBody(HttpStatus.CONFLICT, ex.getMessage());
        body.put("code", "PREREQUISITES_NOT_COMPLETED");
        body.put("studentId", ex.getStudentId());
        body.put("requestedCourseId", ex.getRequestedCourseId());
        body.put("missingPrerequisites", ex.getMissingPrerequisites());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException ex) {
        return buildError(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(AwsError.class)
    public ResponseEntity<Map<String, Object>> handleAwsError(AwsError ex) {
        return buildError(HttpStatus.BAD_GATEWAY, ex.getMessage());
    }

    // ─── Status chosen by the thrower (e.g. CourseTeacherOnlyAspect: 400/403/404) ──

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException ex) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
        return buildError(status, ex.getReason() != null ? ex.getReason() : status.getReasonPhrase());
    }

    // ─── 500 Internal Server Error (fallback) ──────────────────────────────────

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneric(Exception ex) {
        // Spring MVC's own errors (405 wrong method, 404 no route, 415, missing param, ...) already
        // carry the right status: return it instead of turning a client mistake into a 500 + stack trace.
        if (ex instanceof ErrorResponse errorResponse) {
            HttpStatus status = HttpStatus.valueOf(errorResponse.getStatusCode().value());
            return buildError(status, status.getReasonPhrase());
        }
        // Log the details, but never send internal exception messages to the client
        log.error("Unhandled exception", ex);
        return buildError(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");
    }

    // ─── Helper ────────────────────────────────────────────────────────────────

    private ResponseEntity<Map<String, Object>> buildError(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(errorBody(status, message));
    }

    private Map<String, Object> errorBody(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", LocalDateTime.now().toString());
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", message);
        return body;
    }
}
