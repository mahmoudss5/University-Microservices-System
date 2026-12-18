package com.uni.iam.service.impl;

import com.uni.iam.aop.ExecutionTime;
import com.uni.iam.client.AcademicCoreClient;
import com.uni.iam.aop.GeneralLog;
import com.uni.iam.dto.request.UpdateUserRequest;
import com.uni.iam.dto.response.UserResponse;
import com.uni.iam.entity.Role;
import com.uni.iam.entity.Teacher;
import com.uni.iam.entity.User;
import com.uni.iam.exception.DepartmentAlreadySetException;
import com.uni.iam.exception.InvalidDepartmentException;
import com.uni.iam.exception.UserAlreadyExistsException;
import com.uni.iam.exception.UserNotFoundByUsernameException;
import com.uni.iam.exception.UserNotFoundException;
import com.uni.iam.repository.UserRepository;
import com.uni.iam.security.CustomUserDetails;
import com.uni.iam.service.interfaces.UserService;
import com.uni.iam.service.interfaces.KafkaEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.authentication.BadCredentialsException;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final KafkaEventPublisher kafkaEventPublisher;
    private final AcademicCoreClient academicCoreClient;

    @Override
    @ExecutionTime
    @GeneralLog
    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        return toUserResponse(findUserOrThrow(id));
    }

    @Override
    @ExecutionTime
    @GeneralLog
    @Transactional(readOnly = true)
    public UserResponse getUserByUsername(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UserNotFoundByUsernameException(username));
        return toUserResponse(user);
    }

    @Override
    @ExecutionTime
    @GeneralLog
    @Transactional(readOnly = true)
    public List<UserResponse> getAllUsers() {
        return userRepository.findAll().stream().map(this::toUserResponse).toList();
    }

    @Override
    @ExecutionTime
    @GeneralLog
    @Transactional(readOnly = true)
    public List<UserResponse> getUsersByRole(Role role) {
        return userRepository.findAllByRole(role).stream().map(this::toUserResponse).toList();
    }

    @Override
    @ExecutionTime
    @GeneralLog
    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean admin = isAdmin(auth);
        if (!admin && !isSameUser(auth, id)) {
            throw new AccessDeniedException("You can only update your own profile");
        }


        User user = findUserOrThrow(id);

        if (request.getPassword() != null) {
            updatePassword(user, request, admin && !isSameUser(auth, id));
        }


        // Validate the department first so a rejected change never partially updates the profile.
        if (request.getDepartmentId() != null) {
            applyDepartment(user, request.getDepartmentId(), admin);
        }

        if (request.getUsername() != null && !request.getUsername().equals(user.getUsername())) {
            if (userRepository.existsByUsername(request.getUsername())) {
                throw new UserAlreadyExistsException("Username already taken: " + request.getUsername());
            }
            user.setUsername(request.getUsername());
        }

        if (request.getEmail() != null && !request.getEmail().equals(user.getEmail())) {
            if (userRepository.existsByEmail(request.getEmail())) {
                throw new UserAlreadyExistsException("Email already registered: " + request.getEmail());
            }
            user.setEmail(request.getEmail());
        }
     

        User saved = userRepository.save(user);
        kafkaEventPublisher.publishUserUpdatedEvent(saved);
        return toUserResponse(saved);
    }

    // Only an admin resetting someone else's password may skip the old password.
    private void updatePassword(User user, UpdateUserRequest request, boolean adminResettingOtherUser) {
        if (!adminResettingOtherUser
                && (request.getOldPassword() == null
                    || !passwordEncoder.matches(request.getOldPassword(), user.getPassword()))) {
            throw new BadCredentialsException("Invalid old password");
        }
        user.setPassword(passwordEncoder.encode(request.getPassword()));
    }


    @Override
    @ExecutionTime
    @GeneralLog
    @Transactional
    public void deleteUser(Long id) {
        User user = findUserOrThrow(id);
        userRepository.deleteById(id);
        kafkaEventPublisher.publishUserDeletedEvent(user);
    }

    @Override
    @ExecutionTime
    @GeneralLog
    public void activeUser(Long id) {
        User user = findUserOrThrow(id);
        user.setActive(true);
        userRepository.save(user);
        kafkaEventPublisher.publishUserUpdatedEvent(user);
    }

    @Override
    @ExecutionTime
    @GeneralLog
    public void deactiveUser(Long id) {
    User user = findUserOrThrow(id);
    user.setActive(false);
    userRepository.save(user);
    kafkaEventPublisher.publishUserDeactivatedEvent(user);
    }

    private User findUserOrThrow(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }

    private UserResponse toUserResponse(User user) {
        UserResponse response = UserResponse.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .active(user.isActive())
                .role(user.getRole())
                .build();
        if (user instanceof Teacher teacher) {
            response.setDepartmentId(teacher.getDepartmentId());
            response.setDepartmentName(teacher.getDepartmentName());
        }
        return response;
    }

   
    private void applyDepartment(User user, Long departmentId, boolean admin) {
        if (!(user instanceof Teacher teacher)) {
            throw new InvalidDepartmentException("Only teachers can have a department");
        }

        // Sending the department that is already saved is a harmless no-op.
        if (departmentId.equals(teacher.getDepartmentId())) {
            return;
        }

        // Checked before calling academic-core so a locked teacher gets the answer immediately.
        if (teacher.getDepartmentId() != null && !admin) {
            throw new DepartmentAlreadySetException();
        }

        AcademicCoreClient.DepartmentRemoteResponse department = academicCoreClient.getAllDepartments().stream()
                .filter(d -> departmentId.equals(d.getId()))
                .findFirst()
                .orElseThrow(() -> new InvalidDepartmentException("Department not found with id: " + departmentId));

        teacher.setDepartmentId(department.getId());
        teacher.setDepartmentName(department.getName());
    }

    private boolean isAdmin(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private boolean isSameUser(Authentication auth, Long id) {
        return auth != null
                && auth.getPrincipal() instanceof CustomUserDetails principal
                && id.equals(principal.getId());
    }
}
