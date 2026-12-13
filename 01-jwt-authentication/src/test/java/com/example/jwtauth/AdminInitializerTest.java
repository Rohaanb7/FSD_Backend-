package com.example.jwtauth;

import com.example.jwtauth.config.AdminInitializer;
import com.example.jwtauth.model.User;
import com.example.jwtauth.model.enums.Role;
import com.example.jwtauth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminInitializerTest {

    @Test
    void createsDefaultAdminWhenNoAdminExists() {
        UserRepository repo = mock(UserRepository.class);
        PasswordEncoder encoder = new BCryptPasswordEncoder();
        when(repo.countByRolesContaining(Role.ADMIN)).thenReturn(0L);
        when(repo.existsByEmail("admin@example.com")).thenReturn(false);

        var captured = new User[1];
        when(repo.save(any(User.class))).thenAnswer(inv -> {
            captured[0] = inv.getArgument(0);
            return captured[0];
        });

        AdminInitializer initializer = new AdminInitializer(
                repo, encoder, "Administrator", "  ADMIN@example.com ", "Admin@12345");
        initializer.run();

        verify(repo).save(any(User.class));
        assertEquals("admin@example.com", captured[0].getEmail());
        assertEquals(EnumSet.of(Role.ADMIN), captured[0].getRoles());
        assertTrue(encoder.matches("Admin@12345", captured[0].getPassword()));
    }

    @Test
    void skipsCreationWhenAdminAlreadyExists() {
        UserRepository repo = mock(UserRepository.class);
        when(repo.countByRolesContaining(Role.ADMIN)).thenReturn(1L);

        AdminInitializer initializer = new AdminInitializer(
                repo, new BCryptPasswordEncoder(), "Administrator", "admin@example.com", "Admin@12345");
        initializer.run();

        verify(repo, never()).save(any());
    }
}
