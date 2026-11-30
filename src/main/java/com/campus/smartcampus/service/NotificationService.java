package com.campus.smartcampus.service;

import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.entity.NotificationLog;
import com.campus.smartcampus.entity.Registration;
import com.campus.smartcampus.repository.NotificationLogRepository;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationLogRepository notificationLogRepository;

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl = "http://localhost:8080";

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${app.mail.enabled:false}")
    private boolean mailEnabled = false;

    @Value("${app.mail.from:noreply@smartcampus.edu}")
    private String mailFrom = "noreply@smartcampus.edu";

    @Autowired
    public NotificationService(NotificationLogRepository notificationLogRepository) {
        this.notificationLogRepository = notificationLogRepository;
    }

    public List<NotificationLog> getAllNotifications() {
        return notificationLogRepository.findAllByOrderBySentAtDesc();
    }

    public NotificationLog getNotificationById(Long id) {
        return notificationLogRepository.findById(id).orElse(null);
    }

    public List<NotificationLog> getNotificationsByEmail(String email) {
        if (email == null || email.isBlank()) return List.of();
        return notificationLogRepository.findByRecipientEmailIgnoreCaseOrderBySentAtDesc(email.trim());
    }

    public List<NotificationLog> getNotificationsByChannel(String channel) {
        if (channel == null || channel.isBlank() || "ALL".equalsIgnoreCase(channel)) {
            return getAllNotifications();
        }
        return notificationLogRepository.findByChannelOrderBySentAtDesc(channel.toUpperCase().trim());
    }

    public long getCountByChannel(String channel) {
        return notificationLogRepository.countByChannel(channel.toUpperCase().trim());
    }

    public NotificationLog sendBookingConfirmation(Registration reg) {
        Event event = reg.getEvent();
        String eventTitle = event != null ? event.getTitle() : "Smart Campus Event";
        String eventDate = (event != null && event.getDate() != null) ? event.getDate().toString() : "Upcoming";
        String eventVenue = event != null ? event.getVenue() : "Campus Hall";
        String subject = "Confirmed: Admission Pass for " + eventTitle + " [" + reg.getToken() + "]";

        String bodyHtml = buildEmailTemplate(
                "Booking Confirmed & Admission Pass Issued",
                "Dear " + escape(reg.getStudentName()) + ",",
                "Your registration for <strong>" + escape(eventTitle) + "</strong> has been confirmed. Below are your verified admission credentials for entry.",
                reg.getToken(),
                eventDate,
                eventVenue,
                reg.getTickets() + " Pass(es)",
                "Present your QR code pass at the venue entrance. Arrive 15 minutes before the scheduled start time.",
                "View My Admission Passes",
                getNormalizedBaseUrl() + "/my-registrations"
        );

        NotificationLog emailLog = new NotificationLog(reg.getEmail(), reg.getStudentName(), subject, "BOOKING_CONFIRMATION", bodyHtml, "EMAIL");
        emailLog = notificationLogRepository.save(emailLog);
        dispatchRealEmailIfEnabled(reg.getEmail(), subject, bodyHtml);

        try {
            String waContent = "Hello " + reg.getStudentName() + "! Your pass for " + eventTitle +
                    " is confirmed (Token: " + reg.getToken() + "). Gate access at " + eventVenue + ". View pass at: " + getNormalizedBaseUrl() + "/my-registrations";
            NotificationLog waLog = new NotificationLog(
                    reg.getEmail(),
                    reg.getStudentName(),
                    "WhatsApp: " + eventTitle + " Pass Token " + reg.getToken(),
                    "WHATSAPP_PASS",
                    waContent,
                    "WHATSAPP"
            );
            notificationLogRepository.save(waLog);
        } catch (Exception ignored) {
        }

        try {
            String smsContent = "SmartCampus: Pass " + reg.getToken() + " confirmed for " + eventTitle + " on " + eventDate + ". Gate entry requires QR.";
            NotificationLog smsLog = new NotificationLog(
                    reg.getEmail(),
                    reg.getStudentName(),
                    "SMS: Pass " + reg.getToken() + " Confirmed",
                    "SMS_ALERT",
                    smsContent,
                    "SMS"
            );
            notificationLogRepository.save(smsLog);
        } catch (Exception ignored) {
        }

        return emailLog;
    }

    public NotificationLog sendWaitlistPromotionAlert(Registration reg) {
        Event event = reg.getEvent();
        String eventTitle = event != null ? event.getTitle() : "Campus Event";
        String eventDate = (event != null && event.getDate() != null) ? event.getDate().toString() : "Upcoming";
        String eventVenue = event != null ? event.getVenue() : "Campus Hall";
        String subject = "Seat Secured: You've been promoted from Waitlist for " + eventTitle;

        String bodyHtml = buildEmailTemplate(
                "Good News! A Seat Has Opened Up For You",
                "Hello " + escape(reg.getStudentName()) + ",",
                "A previously booked attendee cancelled their ticket for <strong>" + escape(eventTitle) + "</strong>. As the next candidate on the waitlist, you have been automatically promoted to a <strong>CONFIRMED</strong> attendee!",
                reg.getToken(),
                eventDate,
                eventVenue,
                "1 Confirmed Seat",
                "Your admission pass has been automatically activated. Download your ticket or show your QR pass upon arrival.",
                "Download PDF Admission Pass",
                getNormalizedBaseUrl() + "/my-registrations"
        );

        NotificationLog log = new NotificationLog(reg.getEmail(), reg.getStudentName(), subject, "WAITLIST_PROMOTION", bodyHtml);
        return notificationLogRepository.save(log);
    }

    public NotificationLog sendCheckInWelcome(Registration reg) {
        Event event = reg.getEvent();
        String eventTitle = event != null ? event.getTitle() : "Campus Event";
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("hh:mm a, MMM dd");
        String timeStr = reg.getCheckedInAt() != null ? reg.getCheckedInAt().format(dtf) : "Just now";
        String subject = "Welcome: Checked-in to " + eventTitle;

        String bodyHtml = buildEmailTemplate(
                "Door Check-In Verified",
                "Welcome, " + escape(reg.getStudentName()) + "!",
                "Your admission pass for <strong>" + escape(eventTitle) + "</strong> was verified by the entrance scanner at <strong>" + escape(timeStr) + "</strong>. We hope you enjoy the session.",
                reg.getToken(),
                (event != null && event.getDate() != null) ? event.getDate().toString() : "",
                event != null ? event.getVenue() : "",
                "Verified Entry",
                "Following the event, you will receive a link to provide feedback and download your verified Certificate of Participation.",
                "Submit Event Feedback & Rating",
                getNormalizedBaseUrl() + "/events/" + reg.getEventId() + "/feedback"
        );

        NotificationLog log = new NotificationLog(reg.getEmail(), reg.getStudentName(), subject, "CHECKIN_VERIFIED", bodyHtml);
        return notificationLogRepository.save(log);
    }

    public NotificationLog sendCertificateReadyAlert(Registration reg) {
        Event event = reg.getEvent();
        String eventTitle = event != null ? event.getTitle() : "Campus Event";
        String subject = "Official Certificate of Participation Ready: " + eventTitle;

        String bodyHtml = buildEmailTemplate(
                "Official Certificate Issued",
                "Dear " + escape(reg.getStudentName()) + ",",
                "Congratulations on attending <strong>" + escape(eventTitle) + "</strong>! Your official University Certificate of Participation has been generated and digitally verified.",
                reg.getToken(),
                (event != null && event.getDate() != null) ? event.getDate().toString() : "",
                event != null ? event.getVenue() : "",
                "Verified Graduate Pass",
                "Your certificate includes the University seal and cryptographic verification token for your resume and portfolio.",
                "Download E-Certificate (PDF)",
                getNormalizedBaseUrl() + "/registrations/" + reg.getId() + "/certificate"
        );

        NotificationLog log = new NotificationLog(reg.getEmail(), reg.getStudentName(), subject, "CERTIFICATE_READY", bodyHtml);
        return notificationLogRepository.save(log);
    }

    private String buildEmailTemplate(
            String headerTitle, String safeSalutation, String safeMainText,
            String token, String date, String venue, String passes,
            String subNote, String buttonText, String buttonUrl) {

        return "<div style=\"font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; max-width: 600px; margin: 0 auto; background: #ffffff; border: 1px solid #e2e8f0; border-radius: 12px; overflow: hidden; box-shadow: 0 4px 6px -1px rgba(0,0,0,0.05);\">"
                + "<div style=\"background: #0f172a; padding: 24px; text-align: center; color: #ffffff;\">"
                + "<div style=\"display: inline-block; background: #991b1b; color: #ffffff; font-weight: 800; font-size: 0.85rem; padding: 4px 10px; border-radius: 4px; letter-spacing: 0.5px; margin-bottom: 8px;\">EDU</div>"
                + "<h2 style=\"margin: 0; font-size: 1.35rem; color: #f8fafc;\">Smart Campus University</h2>"
                + "<p style=\"margin: 4px 0 0 0; font-size: 0.82rem; color: #94a3b8;\">Official Event Management & Ticketing Office</p>"
                + "</div>"
                + "<div style=\"padding: 28px 24px;\">"
                + "<div style=\"background: #ecfdf5; border-left: 4px solid #10b981; padding: 12px 16px; border-radius: 4px; margin-bottom: 20px;\">"
                + "<strong style=\"color: #065f46; font-size: 1.05rem;\">" + escape(headerTitle) + "</strong>"
                + "</div>"
                + "<p style=\"font-size: 0.95rem; color: #334155; margin-bottom: 12px;\">" + safeSalutation + "</p>"
                + "<p style=\"font-size: 0.92rem; color: #475569; line-height: 1.6; margin-bottom: 20px;\">" + safeMainText + "</p>"
                + "<div style=\"background: #f8fafc; border: 1.5px solid #e2e8f0; border-radius: 8px; padding: 16px; margin-bottom: 24px;\">"
                + "<div style=\"font-size: 0.78rem; text-transform: uppercase; color: #64748b; font-weight: 700; margin-bottom: 6px;\">Admission Verification Token</div>"
                + "<div style=\"font-family: monospace; font-size: 1.25rem; font-weight: 800; color: #0f172a; letter-spacing: 1px;\">" + escape(token) + "</div>"
                + "<div style=\"margin-top: 12px; font-size: 0.84rem; color: #334155; display: flex; flex-direction: column; gap: 4px;\">"
                + "<div><strong>Date:</strong> " + escape(date) + "</div>"
                + "<div><strong>Venue:</strong> " + escape(venue) + "</div>"
                + "<div><strong>Admission:</strong> " + escape(passes) + "</div>"
                + "</div>"
                + "</div>"
                + "<p style=\"font-size: 0.86rem; color: #64748b; line-height: 1.5; margin-bottom: 24px;\">" + escape(subNote) + "</p>"
                + "<div style=\"text-align: center; margin-bottom: 12px;\">"
                + "<a href=\"" + escape(buttonUrl) + "\" style=\"display: inline-block; background: #991b1b; color: #ffffff; text-decoration: none; padding: 12px 28px; border-radius: 6px; font-weight: 700; font-size: 0.95rem;\">" + escape(buttonText) + " &rarr;</a>"
                + "</div>"
                + "</div>"
                + "<div style=\"background: #f1f5f9; padding: 16px 24px; text-align: center; font-size: 0.76rem; color: #64748b; border-top: 1px solid #e2e8f0;\">"
                + "Smart Campus University Center, Innovation Block, Bengaluru, Karnataka, India<br>"
                + "This is an automated system notification from the Smart Campus Portal."
                + "</div>"
                + "</div>";
    }

    private String getNormalizedBaseUrl() {
        return (baseUrl != null && !baseUrl.isBlank()) ? baseUrl.replaceAll("/+$", "") : "http://localhost:8080";
    }

    private void dispatchRealEmailIfEnabled(String toEmail, String subject, String bodyHtml) {
        if (!mailEnabled || mailSender == null || toEmail == null || toEmail.isBlank()) {
            return;
        }
        try {
            MimeMessage msg = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(msg, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(toEmail.trim());
            helper.setSubject(subject);
            helper.setText(bodyHtml, true);
            mailSender.send(msg);
        } catch (Exception ex) {
            log.warn("Optional SMTP delivery skipped/failed for {}: {}", toEmail, ex.getMessage());
        }
    }

    private String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
