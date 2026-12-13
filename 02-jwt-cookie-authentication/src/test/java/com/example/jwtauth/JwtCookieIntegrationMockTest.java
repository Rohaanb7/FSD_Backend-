package com.example.jwtauth;

import com.example.jwtauth.controller.AdminController;
import com.example.jwtauth.controller.AuthController;
import com.example.jwtauth.controller.CsrfController;
import com.example.jwtauth.controller.UserController;
import com.example.jwtauth.exception.GlobalExceptionHandler;
import com.example.jwtauth.mapper.UserMapper;
import com.example.jwtauth.model.User;
import com.example.jwtauth.model.enums.Role;
import com.example.jwtauth.repository.UserRepository;
import com.example.jwtauth.security.AuthCookieService;
import com.example.jwtauth.security.CustomUserDetailsService;
import com.example.jwtauth.security.JwtAuthenticationFilter;
import com.example.jwtauth.security.JwtService;
import com.example.jwtauth.security.SecurityConfig;
import com.example.jwtauth.service.AuthService;
import com.example.jwtauth.service.UserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AuthController.class, CsrfController.class, UserController.class, AdminController.class})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        AuthCookieService.class,
        CustomUserDetailsService.class,
        GlobalExceptionHandler.class,
        UserMapper.class,
        AuthService.class,
        UserService.class
})
class JwtCookieIntegrationMockTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private UserRepository userRepository;

    private final ConcurrentHashMap<String, User> storeById = new ConcurrentHashMap<>();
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

    private record CsrfPair(Cookie cookie, String token) {}

    private CsrfPair fetchCsrf() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.headerName").value("X-XSRF-TOKEN"))
                .andReturn();
        Cookie xsrfCookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(xsrfCookie);
        String token = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("token").asText();
        return new CsrfPair(xsrfCookie, token);
    }

    @Test
    void postWithoutCsrfTokenReturns403ApiError() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@example.com","password":"Admin@12345"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Invalid or missing CSRF token"));
    }

    @Test
    void registerLoginRefreshLogoutAndCookieAuthFlowWork() throws Exception {
        CsrfPair csrf = fetchCsrf();

        // Register sets HttpOnly cookies and returns data: null
        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"John","email":"john@example.com","password":"John@12345"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andReturn();

        List<String> setCookies = regResult.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertEquals(2, setCookies.size());
        assertTrue(setCookies.stream().anyMatch(h -> h.startsWith("ACCESS_TOKEN=") && h.contains("HttpOnly") && h.contains("Path=/api")));
        assertTrue(setCookies.stream().anyMatch(h -> h.startsWith("REFRESH_TOKEN=") && h.contains("HttpOnly") && h.contains("Path=/api/auth")));

        Cookie accessCookie = regResult.getResponse().getCookie("ACCESS_TOKEN");
        Cookie refreshCookie = regResult.getResponse().getCookie("REFRESH_TOKEN");
        assertNotNull(accessCookie);
        assertNotNull(refreshCookie);

        // No cookie -> 401
        mockMvc.perform(get("/api/users/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Profile + user dashboard succeed with access cookie
        mockMvc.perform(get("/api/users/profile").cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("john@example.com"))
                .andExpect(jsonPath("$.data.authorities", hasItem("ROLE_USER")));

        mockMvc.perform(get("/api/users/dashboard").cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("John")));

        // USER cookie denied on admin endpoints -> 403
        mockMvc.perform(get("/api/admin/dashboard").cookie(accessCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Refresh missing cookie -> 401
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isUnauthorized());

        // Refresh with refresh cookie -> 200 and new cookies
        MvcResult refreshRes = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(csrf.cookie(), refreshCookie)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk())
                .andReturn();
        List<String> refreshedCookies = refreshRes.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertTrue(refreshedCookies.stream().anyMatch(h -> h.startsWith("ACCESS_TOKEN=")));
        assertTrue(refreshedCookies.stream().anyMatch(h -> h.startsWith("REFRESH_TOKEN=")));

        // Logout clears both cookies
        MvcResult logoutRes = mockMvc.perform(post("/api/auth/logout")
                        .cookie(csrf.cookie(), accessCookie)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk())
                .andReturn();
        List<String> cleared = logoutRes.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertTrue(cleared.stream().anyMatch(h -> h.startsWith("ACCESS_TOKEN=;") && h.contains("Max-Age=0")));
        assertTrue(cleared.stream().anyMatch(h -> h.startsWith("REFRESH_TOKEN=;") && h.contains("Max-Age=0")));
    }

    @Test
    void adminEndpointsAndCorsEnforceRules() throws Exception {
        CsrfPair csrf = fetchCsrf();

        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@example.com","password":"Admin@12345"}
                                """))
                .andExpect(status().isOk())
                .andReturn();

        Cookie adminAccess = adminLogin.getResponse().getCookie("ACCESS_TOKEN");
        assertNotNull(adminAccess);

        MvcResult createRes = mockMvc.perform(post("/api/admin/users")
                        .cookie(csrf.cookie(), adminAccess)
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Priya","email":"priya@example.com","password":"Priya@12345","roles":["ADMIN"]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andReturn();

        String priyaId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        mockMvc.perform(put("/api/admin/users/" + priyaId + "/roles")
                        .cookie(csrf.cookie(), adminAccess)
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roles":["USER","ADMIN"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roles.length()").value(2));

        // Cors allowed origin succeeds
        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));

        // Cors disallowed origin rejected
        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "https://evil.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }
}
