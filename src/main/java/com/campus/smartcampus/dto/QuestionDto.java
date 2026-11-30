package com.campus.smartcampus.dto;

import com.campus.smartcampus.entity.Question;
import java.time.LocalDateTime;

/**
 * Public-safe Q&A DTO: avoids exposing raw student email addresses while returning
 * both questionText and content aliases cleanly for frontend UI consumers.
 */
public class QuestionDto {

    private Long id;
    private Long eventId;
    private String studentName;
    private String department;
    private String questionText;
    private String content;
    private Integer upvotes;
    private LocalDateTime createdAt;
    private Boolean isAnswered;

    public static QuestionDto fromEntity(Question q) {
        QuestionDto dto = new QuestionDto();
        dto.id = q.getId();
        dto.eventId = q.getEventId();
        dto.studentName = q.getStudentName();
        String rawDept = q.getStudentEmail();
        dto.department = (rawDept != null && !rawDept.contains("@")) ? rawDept : "";
        dto.questionText = q.getQuestionText();
        dto.content = q.getQuestionText();
        dto.upvotes = q.getUpvotes();
        dto.createdAt = q.getCreatedAt();
        dto.isAnswered = Boolean.TRUE.equals(q.getIsAnswered());
        return dto;
    }

    public Long getId() { return id; }
    public Long getEventId() { return eventId; }
    public String getStudentName() { return studentName; }
    public String getDepartment() { return department; }
    public String getQuestionText() { return questionText; }
    public String getContent() { return content; }
    public Integer getUpvotes() { return upvotes; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public Boolean getIsAnswered() { return isAnswered; }
}
