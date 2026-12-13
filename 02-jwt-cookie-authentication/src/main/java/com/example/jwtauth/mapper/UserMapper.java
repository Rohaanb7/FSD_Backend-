package com.example.jwtauth.mapper;

import com.example.jwtauth.dto.user.ProfileResponse;
import com.example.jwtauth.dto.user.UserDashboardResponse;
import com.example.jwtauth.dto.user.UserSummaryResponse;
import com.example.jwtauth.model.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

/*
 * Converts security/model objects into response DTOs, so controllers never build JSON by hand
 * and never expose the User document (which holds the password hash).
 */
@Component
public class UserMapper {

    public ProfileResponse toProfileResponse(UserDetails user) {
        return new ProfileResponse(
                user.getUsername(),
                user.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .toList()
        );
    }

    public UserSummaryResponse toSummary(User user) {
        return new UserSummaryResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRoles(),
                user.getCreatedAt()
        );
    }

    public UserDashboardResponse toUserDashboard(User user) {
        return new UserDashboardResponse(
                user.getName(),
                user.getEmail(),
                user.getRoles(),
                user.getCreatedAt()
        );
    }
}
