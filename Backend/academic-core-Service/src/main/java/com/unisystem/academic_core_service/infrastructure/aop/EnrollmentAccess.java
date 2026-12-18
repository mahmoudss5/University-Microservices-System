package com.unisystem.academic_core_service.infrastructure.aop;

import com.unisystem.academic_core_service.application.port.out.CourseRepositoryPort;
import com.unisystem.academic_core_service.application.port.out.EnrollmentRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.Objects;


@Component("enrollmentAccess")
@RequiredArgsConstructor
public class EnrollmentAccess {

    private static final String ADMIN = "ADMIN";
    private static final String TEACHER = "TEACHER";
    private static final String STUDENT = "STUDENT";

    private final EnrollmentRepositoryPort enrollments;
    private final CourseRepositoryPort courses;


    public boolean isSelfOrAdmin(Long studentId, Authentication auth) {
        if (!isAuthenticated(auth)) return false;
        if (hasRole(auth, ADMIN)) return true;
        Long userId = userId(auth);
        return userId != null && hasRole(auth, STUDENT) && userId.equals(studentId);
    }


    public boolean canModify(Long enrollmentId, Authentication auth) {
        if (!isAuthenticated(auth)) return false;
        if (hasRole(auth, ADMIN)) return true;
        if (enrollmentId == null) return false;

        return enrollments.findById(enrollmentId)
                .map(e -> canModify(e.getStudentId(), e.getCourseId(), auth))
                .orElse(false); // unknown id -> 403, so ids can't be probed
    }


    public boolean canModify(Long studentId, Long courseId, Authentication auth) {
        if (!isAuthenticated(auth)) return false;
        if (hasRole(auth, ADMIN)) return true;

        Long userId = userId(auth);
        if (userId == null) return false;

        if (hasRole(auth, STUDENT) && userId.equals(studentId)) return true;
        return hasRole(auth, TEACHER) && isCourseTeacher(courseId, userId);
    }

    private boolean isCourseTeacher(Long courseId, Long userId) {
        if (courseId == null) return false;
        return courses.findById(courseId)
                .map(c -> Objects.equals(c.getTeacherId(), userId))
                .orElse(false);
    }

    private static boolean isAuthenticated(Authentication auth) {
        return auth != null && auth.isAuthenticated();
    }

    private static Long userId(Authentication auth) {
        try {
            return Long.valueOf(auth.getName());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean hasRole(Authentication auth, String role) {
        String prefixed = "ROLE_" + role;
        return auth.getAuthorities().stream()
                .anyMatch(a -> role.equals(a.getAuthority()) || prefixed.equals(a.getAuthority()));
    }
}
