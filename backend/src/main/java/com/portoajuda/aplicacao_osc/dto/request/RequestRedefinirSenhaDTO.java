package com.portoajuda.aplicacao_osc.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RequestRedefinirSenhaDTO(
        @NotBlank @Size(max = 128) String token,
        @NotBlank @Size(max = 256, message = "A senha precisa ter no máximo 128 caracteres.") String novaSenha,
        @NotBlank @Size(max = 256) String confirmarSenha) {
}
