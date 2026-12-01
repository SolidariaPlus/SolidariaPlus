package com.solidariaplus.membership.membermanagement.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** An omitted field keeps its value; a blank one is rejected. */
public record ContactDetailsInput(
        @Size(max = 20) @Pattern(regexp = ".*\\S.*") String phone,
        @Email @Size(max = 255) @Pattern(regexp = ".*\\S.*") String email,
        @Size(max = 500) @Pattern(regexp = ".*\\S.*") String address) {}
