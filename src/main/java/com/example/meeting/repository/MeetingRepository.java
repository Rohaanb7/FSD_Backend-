package com.example.meeting.repository;

import com.example.meeting.model.Meeting;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface MeetingRepository extends MongoRepository<Meeting, String> {

    List<Meeting> findAllByOrderByMeetingDateAscStartTimeAsc();

    List<Meeting> findByParticipantIdsContainingOrderByMeetingDateAscStartTimeAsc(String participantId);

    List<Meeting> findByParticipantIdsContainingAndMeetingDate(String participantId, LocalDate meetingDate);
}
