package com.campus.smartcampus.controller;

import com.campus.smartcampus.entity.Certificate;
import com.campus.smartcampus.service.CertificateService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

@Controller
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AdminCertificateController {

    private final CertificateService certificateService;

    public AdminCertificateController(CertificateService certificateService) {
        this.certificateService = certificateService;
    }

    @PostMapping("/api/admin/certificates/revoke")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> revokeCertificate(@RequestParam String verificationCode) {
        Certificate revoked = certificateService.revokeCertificate(verificationCode);
        return ResponseEntity.ok(Map.of(
                "verificationCode", revoked.getVerificationCode(),
                "status", revoked.getStatus(),
                "valid", revoked.isValid()
        ));
    }
}
