package com.portoajuda.aplicacao_osc.service;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UsuarioAgeBoundaryTest {
    private final LocalDate today = LocalDate.of(2026, 11, 29);

    @Test
    void acceptsExactlySixteenAndOneHundredTwentyYears() {
        assertEquals(16, UsuarioService.validarIdade(LocalDate.of(2010, 11, 29), today));
        assertEquals(120, UsuarioService.validarIdade(LocalDate.of(1906, 11, 29), today));
    }

    @Test
    void rejectsBelowSixteenAndAboveOneHundredTwentyYears() {
        assertThrows(BadCredentialsException.class,
                () -> UsuarioService.validarIdade(LocalDate.of(2010, 11, 30), today));
        assertThrows(BadCredentialsException.class,
                () -> UsuarioService.validarIdade(LocalDate.of(1905, 11, 28), today));
    }
}
