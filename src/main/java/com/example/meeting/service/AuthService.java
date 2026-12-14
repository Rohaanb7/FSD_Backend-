package com.example.meeting.service;

import com.example.meeting.dto.auth.LoginRequestDto;
import com.example.meeting.dto.auth.RegisterRequestDto;
import com.example.meeting.exception.ConflictException;
import com.example.meeting.model.User;
import com.example.meeting.repository.UserRepository;
import com.example.meeting.security.UserPrincipal;
import java.time.Instant;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;

    public AuthService(UserRepository users,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
    }

    /** Registers either an ORGANIZER or PARTICIPANT in MongoDB. */
    public User register(RegisterRequestDto dto) {
        String normalizedEmail = dto.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("Email is already registered");
        }

        Instant now = Instant.now();
        User user = new User();
        user.setName(dto.name().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(dto.password()));
        user.setRole(dto.role());
        user.setActive(true);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        return users.save(user);
    }

    /** Authenticates email + password via BCrypt and updates lastLoginAt. */
    public UserPrincipal login(LoginRequestDto dto) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(dto.email().trim().toLowerCase(), dto.password()));
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();

        User user = principal.getUser();
        user.setLastLoginAt(Instant.now());
        users.save(user);
        return principal;
    }
}
