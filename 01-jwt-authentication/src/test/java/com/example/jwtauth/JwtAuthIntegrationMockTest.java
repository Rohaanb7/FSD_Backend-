package com.example.jwtauth;

import com.example.jwtauth.controller.AdminController;
import com.example.jwtauth.controller.AuthController;
import com.example.jwtauth.controller.UserController;
import com.example.jwtauth.exception.GlobalExceptionHandler;
import com.example.jwtauth.mapper.UserMapper;
import com.example.jwtauth.model.User;
import com.example.jwtauth.model.enums.Role;
import com.example.jwtauth.repository.UserRepository;
import com.example.jwtauth.security.CustomUserDetailsService;
import com.example.jwtauth.security.JwtAuthenticationFilter;
import com.example.jwtauth.security.JwtService;
import com.example.jwtauth.security.SecurityConfig;
import com.example.jwtauth.service.AuthService;
import com.example.jwtauth.service.UserService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AuthController.class, UserController.class, AdminController.class})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        CustomUserDetailsService.class,
        GlobalExceptionHandler.class,
        UserMapper.class,
        AuthService.class,
        UserService.class
})
class JwtAuthIntegrationMockTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private UserRepository userRepository;

    private final Map<String, User> storeById = new ConcurrentHashMap<>();
    private final AtomicLong idSeq = new AtomicLong(1);

    @BeforeEach
    void setUp() {
        storeById.clear();
        idSeq.set(1);

        User admin = new User("Administrator", "admin@example.com",
                passwordEncoder.encode("Admin@12345"), Set.of(Role.ADMIN));
        admin.setId("admin-1");
        storeById.put(admin.getId(), admin);

        when(userRepository.existsByEmail(any())).thenAnswer(inv -> {
            String email = inv.getArgument(0);
            return storeById.values().stream().anyMatch(u -> u.getEmail().equals(email));
        });
        when(userRepository.findByEmail(any())).thenAnswer(inv -> {
            String email = inv.getArgument(0);
            return storeById.values().stream().filter(u -> u.getEmail().equals(email)).findFirst();
        });
        when(userRepository.findById(any())).thenAnswer(inv -> Optional.ofNullable(storeById.get(inv.getArgument(0))));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) {
                u.setId("user-" + idSeq.getAndIncrement());
            }
            if (u.getCreatedAt() == null) {
                u.setCreatedAt(Instant.now());
            }
            storeById.put(u.getId(), u);
            return u;
        });
        when(userRepository.findAll()).thenAnswer(inv -> List.copyOf(storeById.values()));
        when(userRepository.count()).thenAnswer(inv -> (long) storeById.size());
        when(userRepository.countByRolesContaining(any())).thenAnswer(inv -> {
            Role role = inv.getArgument(0);
            return storeById.values().stream().filter(u -> u.getRoles().contains(role)).count();
        });
        when(userRepository.findTop5ByOrderByCreatedAtDesc()).thenAnswer(inv ->
                storeById.values().stream().limit(5).toList());
    }

    @Test
    void registerAssignsUserRoleHashesPasswordAndRejectsDuplicatesAndInvalidPayloads() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"John","email":"John@Example.com","password":"John@12345"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken", notNullValue()))
                .andExpect(jsonPath("$.data.refreshToken", notNullValue()))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"));

        User saved = storeById.values().stream()
                .filter(u -> "john@example.com".equals(u.getEmail()))
                .findFirst()
                .orElseThrow();
        assertEquals(Set.of(Role.USER), saved.getRoles());
        assertNotEquals("John@12345", saved.getPassword());
        assertTrue(passwordEncoder.matches("John@12345", saved.getPassword()));

        // Duplicate e-mail -> 409
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"John","email":"john@example.com","password":"John@12345"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(409));

        // Validation error -> 400 with field errors
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"","email":"not-an-email","password":"short"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void loginRefreshAndProtectedTokenValidationWork() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"John","email":"john@example.com","password":"John@12345"}
                                """))
                .andExpect(status().isCreated());

        // Wrong password -> 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"john@example.com","password":"WrongPassword"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(401));

        // Login -> 200
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"john@example.com","password":"John@12345"}
                                """))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode data = objectMapper.readTree(loginResult.getResponse().getContentAsString()).path("data");
        String accessToken = data.path("accessToken").asText();
        String refreshToken = data.path("refreshToken").asText();

        // Missing token -> 401
        mockMvc.perform(get("/api/users/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Refresh token rejected as access token -> 401
        mockMvc.perform(get("/api/users/profile")
                        .header("Authorization", "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized());

        // Access token rejected at /refresh -> 401
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", accessToken))))
                .andExpect(status().isUnauthorized());

        // Valid access token -> profile 200 & dashboard 200 & admin 403
        mockMvc.perform(get("/api/users/profile")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("john@example.com"))
                .andExpect(jsonPath("$.data.authorities", hasItem("ROLE_USER")));

        mockMvc.perform(get("/api/users/dashboard")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("John")));

        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(403));

        // Valid refresh -> new tokens
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken", notNullValue()));
    }

    @Test
    void adminCanManageUsersAndCannotRemoveOwnAdminRole() throws Exception {
        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@example.com","password":"Admin@12345"}
                                """))
                .andExpect(status().isOk())
                .andReturn();

        String adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        // Admin dashboard
        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalUsers").value(1))
                .andExpect(jsonPath("$.data.adminCount").value(1));

        // Admin creates a user -> 201 and password never returned
        MvcResult createResult = mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Priya","email":"priya@example.com","password":"Priya@12345","roles":["USER"]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.email").value("priya@example.com"))
                .andReturn();

        String priyaId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // Admin updates Priya's roles -> 200
        mockMvc.perform(put("/api/admin/users/" + priyaId + "/roles")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roles":["USER","ADMIN"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles.length()").value(2));

        // Admin cannot remove own ADMIN role -> 400
        mockMvc.perform(put("/api/admin/users/admin-1/roles")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roles":["USER"]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Invalid enum -> 400
        mockMvc.perform(put("/api/admin/users/" + priyaId + "/roles")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roles":["SUPERUSER"]}
                                """))
                .andExpect(status().isBadRequest());

        // Unknown user -> 404
        mockMvc.perform(put("/api/admin/users/non-existent/roles")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roles":["USER"]}
                                """))
                .andExpect(status().isNotFound());
    }
}
