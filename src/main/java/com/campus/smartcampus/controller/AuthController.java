package com.campus.smartcampus.controller;

import com.campus.smartcampus.dto.UserRegistrationDto;
import com.campus.smartcampus.entity.Event;
import com.campus.smartcampus.entity.Registration;
import com.campus.smartcampus.entity.User;
import com.campus.smartcampus.repository.RegistrationRepository;
import com.campus.smartcampus.service.EventService;
import com.campus.smartcampus.service.UserService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Optional;

@Controller
public class AuthController {

    private final UserService userService;
    private final RegistrationRepository registrationRepository;
    private final EventService eventService;
    private final boolean showDemoLogins;

    public AuthController(
            UserService userService,
            RegistrationRepository registrationRepository,
            EventService eventService,
            @Value("${app.security.show-demo-logins:false}") boolean showDemoLogins) {
        this.userService = userService;
        this.registrationRepository = registrationRepository;
        this.eventService = eventService;
        this.showDemoLogins = showDemoLogins;
    }

    @GetMapping("/login")
    public String login(
            @RequestParam(required = false) String error,
            @RequestParam(required = false) String logout,
            @RequestParam(required = false) String registered,
            Model model) {

        if (registered != null) {
            model.addAttribute("registeredSuccess", "Your account has been created successfully! Please sign in with your credentials.");
        }
        model.addAttribute("showDemoLogins", showDemoLogins);
        return "login";
    }

    @GetMapping("/register")
    public String registerForm(Model model) {
        if (!model.containsAttribute("user")) {
            UserRegistrationDto dto = new UserRegistrationDto();
            dto.setDepartment("Computer Science and Engineering");
            model.addAttribute("user", dto);
        }
        return "register";
    }

    @PostMapping("/register")
    public String processRegistration(
            @Valid @ModelAttribute("user") UserRegistrationDto dto,
            BindingResult result,
            RedirectAttributes redirectAttributes,
            Model model) {

        if (result.hasErrors()) {
            return "register";
        }

        try {
            userService.registerUser(dto);
            redirectAttributes.addFlashAttribute("registeredSuccess",
                    "Account registered successfully for " + dto.getFullName() + "! You can now log in.");
            return "redirect:/login?registered=true";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            return "register";
        } catch (Exception ex) {
            model.addAttribute("errorMessage", "Registration failed. Please verify your details and try again.");
            return "register";
        }
    }

    @GetMapping("/student/dashboard")
    public String studentDashboard(Model model) {
        Optional<User> currentUserOpt = userService.getCurrentUser();
        if (currentUserOpt.isEmpty()) {
            return "redirect:/login";
        }

        User user = currentUserOpt.get();
        model.addAttribute("student", user);

        List<Registration> studentRegistrations = registrationRepository.findByEmailIgnoreCaseOrderByRegisteredAtDesc(user.getEmail());
        model.addAttribute("registrations", studentRegistrations);

        long totalRegistered = studentRegistrations.size();
        long confirmedPasses = studentRegistrations.stream().filter(Registration::isConfirmed).count();
        long checkedInCount = studentRegistrations.stream().filter(Registration::isCheckedIn).count();
        long certificatesCount = studentRegistrations.stream().filter(Registration::canDownloadCertificate).count();

        model.addAttribute("totalRegistered", totalRegistered);
        model.addAttribute("confirmedPasses", confirmedPasses);
        model.addAttribute("checkedInCount", checkedInCount);
        model.addAttribute("certificatesCount", certificatesCount);

        List<Event> upcomingEvents = eventService.getUpcomingEvents();
        model.addAttribute("upcomingEvents", upcomingEvents.stream().limit(4).toList());

        return "student-dashboard";
    }
}
