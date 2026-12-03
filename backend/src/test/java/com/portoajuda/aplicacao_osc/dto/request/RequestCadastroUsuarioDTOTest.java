package com.portoajuda.aplicacao_osc.dto.request;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestCadastroUsuarioDTOTest {
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void requiresSeparateTermsAndPrivacyAcknowledgmentFlags() {
        var accepted = request(true, true);
        assertTrue(validator.validate(accepted).isEmpty());
        assertTrue(validator.validate(request(false, true)).stream()
                .anyMatch(error -> error.getPropertyPath().toString().equals("termosUsoAceitos")));
        assertTrue(validator.validate(request(true, false)).stream()
                .anyMatch(error -> error.getPropertyPath().toString().equals("politicaPrivacidadeCiente")));
    }

    @Test
    void registrationContractDoesNotAcceptClientSelectedDocumentVersions() {
        assertFalse(java.util.Arrays.stream(RequestCadastroUsuarioDTO.class.getRecordComponents())
                .anyMatch(component -> component.getName().toLowerCase().contains("versao")));
    }

    private RequestCadastroUsuarioDTO request(boolean terms, boolean privacy) {
        return new RequestCadastroUsuarioDTO("52998224725", "01000000", "Usuária Sintética", null,
                LocalDate.of(1990, 1, 1), "fixture@example.invalid", "PREFIRO_NAO_INFORMAR",
                null, "SenhaValida1!", terms, privacy);
    }
}
