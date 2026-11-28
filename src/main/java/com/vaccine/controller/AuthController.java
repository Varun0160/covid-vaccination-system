package com.vaccine.controller;

import com.vaccine.dto.*;
import com.vaccine.enums.Role;
import com.vaccine.service.AuthService;
import com.vaccine.service.PasswordResetService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    private static final String FORGOT_MESSAGE =
            "If that email is registered, a reset link has been sent.";

    @PostMapping("/user/forgot-password")
    public MessageResponse userForgot(@Valid @RequestBody ForgotPasswordRequest req) {
        passwordResetService.requestReset(req.email(), Role.USER);
        return new MessageResponse(FORGOT_MESSAGE);
    }

    @PostMapping("/admin/forgot-password")
    public MessageResponse adminForgot(@Valid @RequestBody ForgotPasswordRequest req) {
        passwordResetService.requestReset(req.email(), Role.ADMIN);
        return new MessageResponse(FORGOT_MESSAGE);
    }

    @PostMapping("/reset-password")
    public ResetPasswordResponse reset(@Valid @RequestBody ResetPasswordRequest req) {
        Role role = passwordResetService.resetPassword(req.token(), req.newPassword());
        return new ResetPasswordResponse("Password changed successfully", role);
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(req));
    }

    @PostMapping("/user/login")
    public AuthResponse userLogin(@Valid @RequestBody LoginRequest req) {
        return authService.login(req, Role.USER);
    }

    @PostMapping("/admin/login")
    public AuthResponse adminLogin(@Valid @RequestBody LoginRequest req) {
        return authService.login(req, Role.ADMIN);
    }
}