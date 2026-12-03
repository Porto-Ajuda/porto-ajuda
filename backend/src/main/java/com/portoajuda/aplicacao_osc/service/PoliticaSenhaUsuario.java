package com.portoajuda.aplicacao_osc.service;

/** Shared policy for new credentials. Login deliberately does not call this policy. */
public final class PoliticaSenhaUsuario {
    public static final int MIN_CARACTERES = 8;
    public static final int MAX_CARACTERES = 128;

    private PoliticaSenhaUsuario() {
    }

    public static String erro(String senha) {
        if (senha == null || senha.codePointCount(0, senha.length()) < MIN_CARACTERES) {
            return "A senha precisa ter pelo menos 8 caracteres.";
        }
        if (senha.codePointCount(0, senha.length()) > MAX_CARACTERES) {
            return "A senha precisa ter no máximo 128 caracteres.";
        }
        if (!senha.matches("(?s).*[A-Z].*")) return "A senha precisa conter uma letra maiúscula.";
        if (!senha.matches("(?s).*[a-z].*")) return "A senha precisa conter uma letra minúscula.";
        if (!senha.matches("(?s).*[0-9].*")) return "A senha precisa conter um número.";
        if (!senha.matches("(?s).*[^A-Za-z0-9].*")) return "A senha precisa conter um caractere especial.";
        return null;
    }

    public static void validar(String senha) {
        String erro = erro(senha);
        if (erro != null) throw new IllegalArgumentException(erro);
    }
}
