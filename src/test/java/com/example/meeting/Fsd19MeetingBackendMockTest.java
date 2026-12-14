package com.example.meeting;

import com.example.meeting.controller.AuthController;
import com.example.meeting.controller.HealthController;
import com.example.meeting.controller.MeetingController;
import com.example.meeting.controller.UserController;
import com.example.meeting.exception.GlobalExceptionHandler;
import com.example.meeting.model.Meeting;
import com.example.meeting.model.User;
import com.example.meeting.model.enums.Role;
import com.example.meeting.repository.MeetingRepository;
import com.example.meeting.repository.UserRepository;
import com.example.meeting.security.CustomUserDetailsService;
import com.example.meeting.security.JwtAuthenticationFilter;
import com.example.meeting.security.JwtService;
import com.example.meeting.security.SecurityConfig;
import com.example.meeting.service.AuthService;
import com.example.meeting.service.MeetingService;
import com.example.meeting.service.UserService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AuthController.class, UserController.class, MeetingController.class, HealthController.class})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        CustomUserDetailsService.class,
        GlobalExceptionHandler.class,
        AuthService.class,
        UserService.class,
        MeetingService.class
})
class Fsd19MeetingBackendMockTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private MeetingRepository meetingRepository;

    private final ConcurrentHashMap<String, User> usersById = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Meeting> meetingsById = new ConcurrentHashMap<>();
    private final AtomicLong userSeq = new AtomicLong(1);
    private final AtomicLong meetingSeq = new AtomicLong(1);

    @BeforeEach
    void setUp() {
        usersById.clear();
        meetingsById.clear();
        userSeq.set(1);
        meetingSeq.set(1);

        when(userRepository.existsByEmailIgnoreCase(any())).thenAnswer(inv -> {
            String email = inv.getArgument(0);
            return usersById.values().stream().anyMatch(u -> u.getEmail().equalsIgnoreCase(email));
        });
        when(userRepository.findByEmailIgnoreCase(any())).thenAnswer(inv -> {
            String email = inv.getArgument(0);
            return usersById.values().stream()
                    .filter(u -> u.getEmail().equalsIgnoreCase(email))
                    .findFirst();
        });
        when(userRepository.findById(any())).thenAnswer(inv ->
                Optional.ofNullable(usersById.get(inv.getArgument(0))));
        when(userRepository.findByRoleOrderByNameAsc(any())).thenAnswer(inv -> {
            Role role = inv.getArgument(0);
            return usersById.values().stream()
                    .filter(u -> u.getRole() == role)
                    .sorted(Comparator.comparing(User::getName, String.CASE_INSENSITIVE_ORDER))
                    .toList();
        });
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) {
                u.setId("user-" + userSeq.getAndIncrement());
            }
            if (u.getCreatedAt() == null) {
                u.setCreatedAt(Instant.now());
            }
            usersById.put(u.getId(), u);
            return u;
        });

        when(meetingRepository.save(any(Meeting.class))).thenAnswer(inv -> {
            Meeting m = inv.getArgument(0);
            if (m.getId() == null) {
                m.setId("mtg-" + meetingSeq.getAndIncrement());
            }
            if (m.getVersion() == null) {
                m.setVersion(0L);
            }
            meetingsById.put(m.getId(), m);
            return m;
        });
        when(meetingRepository.findById(any())).thenAnswer(inv ->
                Optional.ofNullable(meetingsById.get(inv.getArgument(0))));
        when(meetingRepository.findAllByOrderByMeetingDateAscStartTimeAsc()).thenAnswer(inv ->
                meetingsById.values().stream()
                        .sorted(Comparator.comparing(Meeting::getMeetingDate).thenComparing(Meeting::getStartTime))
                        .toList());
        when(meetingRepository.findByParticipantIdsContainingOrderByMeetingDateAscStartTimeAsc(any())).thenAnswer(inv -> {
            String pid = inv.getArgument(0);
            return meetingsById.values().stream()
                    .filter(m -> m.getParticipantIds().contains(pid))
                    .sorted(Comparator.comparing(Meeting::getMeetingDate).thenComparing(Meeting::getStartTime))
                    .toList();
        });
        when(meetingRepository.findByParticipantIdsContainingAndMeetingDate(any(), any())).thenAnswer(inv -> {
            String pid = inv.getArgument(0);
            LocalDate date = inv.getArgument(1);
            return meetingsById.values().stream()
                    .filter(m -> m.getParticipantIds().contains(pid) && date.equals(m.getMeetingDate()))
                    .toList();
        });
    }

    private record CsrfPair(Cookie cookie, String token) {
    }

    private CsrfPair fetchCsrf() throws Exception {
        MvcResult res = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrfCookie = res.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(xsrfCookie);
        String token = objectMapper.readTree(res.getResponse().getContentAsString()).path("token").asText();
        return new CsrfPair(xsrfCookie, token);
    }

    private record AuthContext(String userId, Cookie accessCookie) {
    }

    private AuthContext registerAndLogin(CsrfPair csrf, String name, String email, String role) throws Exception {
        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","email":"%s","password":"Password@123","role":"%s"}
                                """.formatted(name, email, role)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andReturn();
        String userId = objectMapper.readTree(reg.getResponse().getContentAsString()).path("data").path("id").asText();

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"Password@123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.role").value(role))
                .andReturn();

        Cookie accessCookie = login.getResponse().getCookie("accessToken");
        assertNotNull(accessCookie);
        assertTrue(accessCookie.isHttpOnly());
        return new AuthContext(userId, accessCookie);
    }

    @Test
    void authenticationCsrfAndRbacEnforced() throws Exception {
        CsrfPair csrf = fetchCsrf();

        // Missing auth -> 401
        mockMvc.perform(get("/api/meetings"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Missing CSRF on POST -> 403
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"NoCsrf","email":"nocsrf@example.com","password":"Password@123","role":"ORGANIZER"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        AuthContext org = registerAndLogin(csrf, "Alice Organizer", "alice@org.com", "ORGANIZER");
        AuthContext part = registerAndLogin(csrf, "Bob Participant", "bob@part.com", "PARTICIPANT");

        // Duplicate email -> 409
        mockMvc.perform(post("/api/auth/register")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Alice Dup","email":"alice@org.com","password":"Password@123","role":"ORGANIZER"}
                                """))
                .andExpect(status().isConflict());

        // Current user endpoint
        mockMvc.perform(get("/api/users/me").cookie(part.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("bob@part.com"));

        // PARTICIPANT blocked from ORGANIZER endpoints -> 403
        mockMvc.perform(post("/api/meetings")
                        .cookie(csrf.cookie(), part.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Blocked","meetingDate":"2026-12-20","startTime":"10:00","endTime":"11:00"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users/participants").cookie(part.accessCookie()))
                .andExpect(status().isForbidden());

        // ORGANIZER lists participants
        mockMvc.perform(get("/api/users/participants").cookie(org.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // CORS check for https://meetingproject.streamlit.app
        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "https://meetingproject.streamlit.app")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://meetingproject.streamlit.app"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));

        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "https://untrusted.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());

        // Logout clears cookie
        MvcResult logoutRes = mockMvc.perform(post("/api/auth/logout")
                        .cookie(csrf.cookie(), org.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(logoutRes.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .anyMatch(h -> h.startsWith("accessToken=;") && h.contains("Max-Age=0")));
    }

    @Test
    void overlapConflictRejectedAndBackToBackAllowed() throws Exception {
        CsrfPair csrf = fetchCsrf();
        AuthContext org = registerAndLogin(csrf, "Organizer", "org@example.com", "ORGANIZER");
        AuthContext p1 = registerAndLogin(csrf, "Priya", "priya@example.com", "PARTICIPANT");
        AuthContext p2 = registerAndLogin(csrf, "Rohan", "rohan@example.com", "PARTICIPANT");

        // Invalid time range (endTime <= startTime) -> 400
        mockMvc.perform(post("/api/meetings")
                        .cookie(csrf.cookie(), org.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Bad Range","meetingDate":"2026-12-20","startTime":"11:00","endTime":"10:00"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.validTimeRange").exists());

        // Meeting A: 2026-12-20 10:00-11:00 with p1
        MvcResult createARes = mockMvc.perform(post("/api/meetings")
                        .cookie(csrf.cookie(), org.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title":"Architecture Sync",
                                  "description":"Review database indexing",
                                  "meetingDate":"2026-12-20",
                                  "startTime":"10:00",
                                  "endTime":"11:00",
                                  "participantIds":["%s"]
                                }
                                """.formatted(p1.userId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.participants.length()").value(1))
                .andReturn();
        String meetingAId = objectMapper.readTree(createARes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // Meeting B: 2026-12-20 10:30-11:30 (overlaps Meeting A)
        MvcResult createBRes = mockMvc.perform(post("/api/meetings")
                        .cookie(csrf.cookie(), org.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title":"Design Review",
                                  "meetingDate":"2026-12-20",
                                  "startTime":"10:30",
                                  "endTime":"11:30"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String meetingBId = objectMapper.readTree(createBRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // Assigning [p2, p1] to Meeting B must fail with 409 because p1 conflicts, and p2 must NOT be saved
        mockMvc.perform(post("/api/meetings/" + meetingBId + "/participants")
                        .cookie(csrf.cookie(), org.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"participantIds":["%s","%s"]}
                                """.formatted(p2.userId(), p1.userId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("conflict")))
                .andExpect(jsonPath("$.errors." + p1.userId(), containsString("Architecture Sync")));

        mockMvc.perform(get("/api/meetings/" + meetingBId).cookie(org.accessCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.participants.length()").value(0));

        // Creating a meeting with an overlapping participant inline also fails atomically (not saved)
        mockMvc.perform(post("/api/meetings")
                        .cookie(csrf.cookie(), org.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title":"Should Not Persist",
                                  "meetingDate":"2026-12-20",
                                  "startTime":"09:30",
                                  "endTime":"10:30",
                                  "participantIds":["%s"]
                                }
                                """.formatted(p1.userId())))
                .andExpect(status().isConflict());

        // Back-to-back meeting (11:00-12:00) for p1 succeeds
        mockMvc.perform(post("/api/meetings")
                        .cookie(csrf.cookie(), org.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title":"Sprint Planning",
                                  "meetingDate":"2026-12-20",
                                  "startTime":"11:00",
                                  "endTime":"12:00",
                                  "participantIds":["%s"]
                                }
                                """.formatted(p1.userId())))
                .andExpect(status().isCreated());

        // Role-scoped views: p1 sees 2 invited meetings; p1 cannot view uninvited Meeting B (403)
        MvcResult p1List = mockMvc.perform(get("/api/meetings/my").cookie(p1.accessCookie()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode p1Content = objectMapper.readTree(p1List.getResponse().getContentAsString())
                .path("data").path("content");
        assertEquals(2, p1Content.size());

        mockMvc.perform(get("/api/meetings/" + meetingBId).cookie(p1.accessCookie()))
                .andExpect(status().isForbidden());

        // Removing p1 from Meeting A frees 10:00-11:00, so scheduling p1 into a new 10:00-11:00 meeting succeeds
        mockMvc.perform(delete("/api/meetings/" + meetingAId + "/participants/" + p1.userId())
                        .cookie(csrf.cookie(), org.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.participants.length()").value(0));

        mockMvc.perform(post("/api/meetings")
                        .cookie(csrf.cookie(), org.accessCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title":"Replacement Sync",
                                  "meetingDate":"2026-12-20",
                                  "startTime":"10:00",
                                  "endTime":"11:00",
                                  "participantIds":["%s"]
                                }
                                """.formatted(p1.userId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.participants[0].userId").value(p1.userId()));
    }
}
