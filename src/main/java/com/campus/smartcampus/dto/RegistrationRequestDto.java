package com.campus.smartcampus.dto;

import jakarta.validation.constraints.*;

/**
 * Validated request DTO for individual registrations. Prevents mass-assignment
 * of server-owned fields (token, status, paymentAmount, paymentId).
 */
public class RegistrationRequestDto {

    @NotBlank(message = "Student name is required")
    @Size(max = 120, message = "Student name must not exceed 120 characters")
    private String studentName;

    @NotBlank(message = "Email is required")
    @Email(message = "Please enter a valid email address")
    @Size(max = 120, message = "Email must not exceed 120 characters")
    private String email;

    @NotBlank(message = "Department is required")
    @Size(max = 100, message = "Department must not exceed 100 characters")
    private String department;

    @NotNull(message = "Event ID is required")
    private Long eventId;

    @NotNull(message = "Number of tickets is required")
    @Min(value = 1, message = "At least 1 ticket is required")
    @Max(value = 10, message = "Maximum 10 tickets allowed")
    private Integer tickets = 1;

    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public Long getEventId() { return eventId; }
    public void setEventId(Long eventId) { this.eventId = eventId; }
    public Integer getTickets() { return tickets; }
    public void setTickets(Integer tickets) { this.tickets = tickets; }
}
