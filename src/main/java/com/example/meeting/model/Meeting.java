package com.example.meeting.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "meetings")
@CompoundIndex(name = "idx_meeting_date_time", def = "{'meetingDate': 1, 'startTime': 1, 'endTime': 1}")
public class Meeting {

    @Id
    private String id;

    private String title;

    private String description;

    private LocalDate meetingDate;

    private LocalTime startTime;

    private LocalTime endTime;

    private UserSnapshot organizer;

    @Indexed
    private List<String> participantIds = new ArrayList<>();

    private List<ParticipantSnapshot> participants = new ArrayList<>();

    private Instant createdAt;

    private Instant updatedAt;

    @Version
    private Long version;

    public Meeting() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDate getMeetingDate() {
        return meetingDate;
    }

    public void setMeetingDate(LocalDate meetingDate) {
        this.meetingDate = meetingDate;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalTime startTime) {
        this.startTime = startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalTime endTime) {
        this.endTime = endTime;
    }

    public UserSnapshot getOrganizer() {
        return organizer;
    }

    public void setOrganizer(UserSnapshot organizer) {
        this.organizer = organizer;
    }

    public List<String> getParticipantIds() {
        return participantIds;
    }

    public void setParticipantIds(List<String> participantIds) {
        this.participantIds = participantIds == null ? new ArrayList<>() : participantIds;
    }

    public List<ParticipantSnapshot> getParticipants() {
        return participants;
    }

    public void setParticipants(List<ParticipantSnapshot> participants) {
        this.participants = participants == null ? new ArrayList<>() : participants;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }

    public static class UserSnapshot {
        private String userId;
        private String name;
        private String email;

        public UserSnapshot() {
        }

        public UserSnapshot(String userId, String name, String email) {
            this.userId = userId;
            this.name = name;
            this.email = email;
        }

        public String getUserId() {
            return userId;
        }

        public void setUserId(String userId) {
            this.userId = userId;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }
    }

    public static class ParticipantSnapshot {
        private String userId;
        private String name;
        private String email;
        private Instant assignedAt;

        public ParticipantSnapshot() {
        }

        public ParticipantSnapshot(String userId, String name, String email, Instant assignedAt) {
            this.userId = userId;
            this.name = name;
            this.email = email;
            this.assignedAt = assignedAt;
        }

        public String getUserId() {
            return userId;
        }

        public void setUserId(String userId) {
            this.userId = userId;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public Instant getAssignedAt() {
            return assignedAt;
        }

        public void setAssignedAt(Instant assignedAt) {
            this.assignedAt = assignedAt;
        }
    }
}
