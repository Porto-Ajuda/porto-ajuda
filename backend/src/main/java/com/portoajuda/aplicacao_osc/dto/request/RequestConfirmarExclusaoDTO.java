package com.portoajuda.aplicacao_osc.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RequestConfirmarExclusaoDTO(
        @NotBlank(message = "Confirme sua senha atual") @Size(max = 256) String senha) {
}
