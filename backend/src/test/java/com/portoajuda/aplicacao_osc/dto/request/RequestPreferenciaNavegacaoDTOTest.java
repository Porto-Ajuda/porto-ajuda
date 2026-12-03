package com.portoajuda.aplicacao_osc.dto.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

class RequestPreferenciaNavegacaoDTOTest {
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void acceptsOnlySupportedProvidersAndRequiresAValue() {
        for (String value : new String[] { "ALWAYS_ASK", "GOOGLE_MAPS", "WAZE", "UBER" }) {
            assertTrue(validator.validate(new RequestPreferenciaNavegacaoDTO(value)).isEmpty(), value);
        }
        assertEquals(1, validator.validate(new RequestPreferenciaNavegacaoDTO("maps.google.com")).size());
        assertEquals(1, validator.validate(new RequestPreferenciaNavegacaoDTO(null)).size());
    }
}
