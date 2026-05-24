package com.att.tdp.issueflow.user;

import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.common.EntityNotFoundException;
import com.att.tdp.issueflow.security.SecurityUtils;
import com.att.tdp.issueflow.user.dto.CreateUserRequest;
import com.att.tdp.issueflow.user.dto.UpdateUserRequest;
import com.att.tdp.issueflow.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    public UserResponse createUser(CreateUserRequest request) {
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new IllegalArgumentException("Username already exists: " + request.getUsername());
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("Email already exists: " + request.getEmail());
        }
        User user = User.builder()
                .username(request.getUsername())
                .email(request.getEmail())
                .fullName(request.getFullName())
                .role(UserRole.DEVELOPER)
                .password(passwordEncoder.encode(request.getPassword()))
                .build();
        UserResponse response = toResponse(userRepository.save(user));
        auditLogService.log("USER", response.getId(), "CREATE", response.getUsername(), response.getId(), Map.of("username", response.getUsername()));
        return response;
    }

    public List<UserResponse> getAllUsers() {
        return userRepository.findAll().stream().map(this::toResponse).toList();
    }

    public UserResponse getUserById(Long id) {
        return toResponse(findOrThrow(id));
    }

    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        User user = findOrThrow(id);
        if (request.getFullName() != null) user.setFullName(request.getFullName());
        if (request.getRole() != null) {
            if (!SecurityUtils.currentUserIsAdmin()) {
                throw new AccessDeniedException("Only ADMIN can change user roles");
            }
            user.setRole(request.getRole());
        }
        UserResponse response = toResponse(userRepository.save(user));
        auditLogService.log("USER", id, "UPDATE", response.getUsername(), id, Map.of("fullName", response.getFullName()));
        return response;
    }

    public void deleteUser(Long id) {
        User user = findOrThrow(id);
        userRepository.deleteById(id);
        auditLogService.log("USER", id, "DELETE", user.getUsername(), id, Map.of());
    }

    public UserResponse getUserByUsername(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("User", username));
        return toResponse(user);
    }

    public User findOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("User", id));
    }

    public UserResponse toResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}
