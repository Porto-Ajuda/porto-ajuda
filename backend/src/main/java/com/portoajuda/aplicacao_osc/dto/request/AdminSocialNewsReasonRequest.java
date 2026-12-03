package com.portoajuda.aplicacao_osc.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminSocialNewsReasonRequest(@NotBlank @Size(max = 2000) String reason) {}
