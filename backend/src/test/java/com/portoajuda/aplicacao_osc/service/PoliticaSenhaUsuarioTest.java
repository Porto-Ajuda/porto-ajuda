package com.portoajuda.aplicacao_osc.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PoliticaSenhaUsuarioTest {
    @Test
    void enforcesEightCharacterBoundaryAndDisplayedCharacterClasses() {
        assertEquals("A senha precisa ter pelo menos 8 caracteres.", PoliticaSenhaUsuario.erro("Abc123!"));
        assertNull(PoliticaSenhaUsuario.erro("Abcdef1!"));
        assertEquals("A senha precisa conter uma letra maiúscula.", PoliticaSenhaUsuario.erro("abcdef1!"));
        assertEquals("A senha precisa conter uma letra minúscula.", PoliticaSenhaUsuario.erro("ABCDEF1!"));
        assertEquals("A senha precisa conter um número.", PoliticaSenhaUsuario.erro("Abcdefg!"));
        assertEquals("A senha precisa conter um caractere especial.", PoliticaSenhaUsuario.erro("Abcdefg1"));
    }

    @Test
    void capsUnicodeCodePointsAt128WithoutTruncation() {
        String maxAscii = "A" + "b".repeat(125) + "1!";
        String maxUnicode = "A" + "b".repeat(124) + "1!😀";
        assertEquals(128, maxAscii.codePointCount(0, maxAscii.length()));
        assertNull(PoliticaSenhaUsuario.erro(maxAscii));
        assertEquals(128, maxUnicode.codePointCount(0, maxUnicode.length()));
        assertNull(PoliticaSenhaUsuario.erro(maxUnicode));
        assertEquals("A senha precisa ter no máximo 128 caracteres.",
                PoliticaSenhaUsuario.erro(maxUnicode + "x"));
        assertNull(PoliticaSenhaUsuario.erro("Abcdef1!😀"));
    }
}
