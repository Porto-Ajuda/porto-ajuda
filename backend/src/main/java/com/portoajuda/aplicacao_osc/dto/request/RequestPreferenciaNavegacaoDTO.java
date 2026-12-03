package com.portoajuda.aplicacao_osc.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record RequestPreferenciaNavegacaoDTO(
        @NotBlank
        @Pattern(regexp = "ALWAYS_ASK|GOOGLE_MAPS|WAZE|UBER")
        String aplicativoNavegacao) {}
