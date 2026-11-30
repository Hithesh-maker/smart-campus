package com.campus.smartcampus.controller;

import com.campus.smartcampus.config.CampusSecurityService;
import com.campus.smartcampus.dto.StaffUserCreateDto;
import com.campus.smartcampus.entity.User;
import com.campus.smartcampus.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

@Controller
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AdminUserController {

    private final UserService userService;
    private final CampusSecurityService campusSecurityService;

    public AdminUserController(UserService userService, CampusSecurityService campusSecurityService) {
        this.userService = userService;
        this.campusSecurityService = campusSecurityService;
    }

    @GetMapping("/admin/users")
    public String listStaffUsers(Model model) {
        if (!model.containsAttribute("staffForm")) {
            model.addAttribute("staffForm", new StaffUserCreateDto());
        }
        model.addAttribute("coordinators", campusSecurityService.getAllCoordinators());
        return "admin-users";
    }

    @PostMapping("/admin/users/create")
    public String createStaffUserMvc(
            @Valid @ModelAttribute("staffForm") StaffUserCreateDto dto,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (result.hasErrors()) {
            model.addAttribute("coordinators", campusSecurityService.getAllCoordinators());
            return "admin-users";
        }
        try {
            User created = userService.createStaffUser(dto);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Staff account created for " + created.getUsername() + " (" + created.getRole() + ").");
            return "redirect:/admin/users";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("coordinators", campusSecurityService.getAllCoordinators());
            return "admin-users";
        }
    }

    @PostMapping("/api/admin/users")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> createStaffUserApi(@Valid @RequestBody StaffUserCreateDto dto) {
        User created = userService.createStaffUser(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "id", created.getId(),
                "username", created.getUsername(),
                "email", created.getEmail(),
                "department", created.getDepartment(),
                "role", created.getRole()
        ));
    }
}
