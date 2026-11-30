package com.campus.smartcampus.dto;

import com.campus.smartcampus.entity.Registration;
import java.time.LocalDateTime;

public class RegistrationResponseDto {

    private Long id;
    private Long eventId;
    private String eventTitle;
    private String eventDepartment;
    private String studentName;
    private String email;
    private String department;
    private Integer tickets;
    private String status;
    private String token;
    private LocalDateTime registeredAt;
    private LocalDateTime checkedInAt;
    private Integer waitlistPosition;
    private String paymentId;
    private Double paymentAmount;

    public static RegistrationResponseDto fromEntity(Registration reg) {
        RegistrationResponseDto dto = new RegistrationResponseDto();
        dto.id = reg.getId();
        dto.eventId = reg.getEventId();
        if (reg.getEvent() != null) {
            dto.eventTitle = reg.getEvent().getTitle();
            dto.eventDepartment = reg.getEvent().getDepartment();
        }
        dto.studentName = reg.getStudentName();
        dto.email = reg.getEmail();
        dto.department = reg.getDepartment();
        dto.tickets = reg.getTickets();
        dto.status = reg.getStatus();
        dto.token = reg.getToken();
        dto.registeredAt = reg.getRegisteredAt();
        dto.checkedInAt = reg.getCheckedInAt();
        dto.waitlistPosition = reg.getWaitlistPosition();
        dto.paymentId = reg.getPaymentId();
        dto.paymentAmount = reg.getPaymentAmount();
        return dto;
    }

    public Long getId() { return id; }
    public Long getEventId() { return eventId; }
    public String getEventTitle() { return eventTitle; }
    public String getEventDepartment() { return eventDepartment; }
    public String getStudentName() { return studentName; }
    public String getEmail() { return email; }
    public String getDepartment() { return department; }
    public Integer getTickets() { return tickets; }
    public String getStatus() { return status; }
    public String getToken() { return token; }
    public LocalDateTime getRegisteredAt() { return registeredAt; }
    public LocalDateTime getCheckedInAt() { return checkedInAt; }
    public Integer getWaitlistPosition() { return waitlistPosition; }
    public String getPaymentId() { return paymentId; }
    public Double getPaymentAmount() { return paymentAmount; }
}
