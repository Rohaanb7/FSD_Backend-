package com.example.meeting.service;

import com.example.meeting.dto.common.PageResponseDto;
import com.example.meeting.dto.user.UserResponseDto;
import com.example.meeting.exception.ResourceNotFoundException;
import com.example.meeting.mapper.DtoMapper;
import com.example.meeting.model.User;
import com.example.meeting.model.enums.Role;
import com.example.meeting.repository.UserRepository;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class UserService {

    private final UserRepository users;

    public UserService(UserRepository users) {
        this.users = users;
    }

    public User get(String id) {
        return users.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    public PageResponseDto<UserResponseDto> listParticipants(Integer page, Integer size) {
        int p = Math.max(0, page == null ? 0 : page);
        int n = Math.min(100, Math.max(1, size == null ? 20 : size));

        List<UserResponseDto> all = users.findByRoleOrderByNameAsc(Role.PARTICIPANT).stream()
                .map(DtoMapper::user)
                .toList();

        int from = Math.min(p * n, all.size());
        int to = Math.min(from + n, all.size());
        int totalPages = (int) Math.ceil((double) all.size() / n);
        return new PageResponseDto<>(
                all.subList(from, to),
                p,
                n,
                all.size(),
                totalPages,
                p >= Math.max(0, totalPages - 1));
    }
}
