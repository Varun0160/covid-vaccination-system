package com.vaccine.dto;

import com.vaccine.enums.Role;

public record ResetPasswordResponse(String message, Role role) {}