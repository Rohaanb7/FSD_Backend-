package com.example.jwtauth.service;

import com.example.jwtauth.dto.admin.AdminDashboardResponse;
import com.example.jwtauth.dto.admin.CreateUserRequest;
import com.example.jwtauth.dto.user.UserDashboardResponse;
import com.example.jwtauth.dto.user.UserSummaryResponse;
import com.example.jwtauth.mapper.UserMapper;
import com.example.jwtauth.model.User;
import com.example.jwtauth.model.enums.Role;
import com.example.jwtauth.repository.UserRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/* Dashboards and role management. Who may call what is decided in the controllers and SecurityConfig. */
@Service
public class UserService {
    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, UserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    public UserDashboardResponse userDashboard(String email) {
        return userMapper.toUserDashboard(findByEmail(email));
    }

    public AdminDashboardResponse adminDashboard() {
        return new AdminDashboardResponse(
                userRepository.count(),
                userRepository.countByRolesContaining(Role.ADMIN),
                userRepository.countByRolesContaining(Role.USER),
                userRepository.findTop5ByOrderByCreatedAtDesc().stream()
                        .map(userMapper::toSummary)
                        .toList()
        );
    }

    public List<UserSummaryResponse> listUsers() {
        return userRepository.findAll().stream()
                .map(userMapper::toSummary)
                .toList();
    }

    /* ADMIN only: create a USER or another ADMIN. Public /api/auth/register always gives USER. */
    public UserSummaryResponse createUser(CreateUserRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }
        User user = new User(
                request.name().trim(),
                email,
                passwordEncoder.encode(request.password()),
                EnumSet.copyOf(request.roles())
        );
        try {
            return userMapper.toSummary(userRepository.save(user));
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }
    }

    public UserSummaryResponse updateRoles(String id, Set<Role> roles, String currentAdminEmail) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        // An admin must not lock themselves out by removing their own ADMIN role
        if (user.getEmail().equals(currentAdminEmail) && !roles.contains(Role.ADMIN)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "You cannot remove the ADMIN role from your own account");
        }

        user.setRoles(EnumSet.copyOf(roles));
        return userMapper.toSummary(userRepository.save(user));
    }

    private User findByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }
}
