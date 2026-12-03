package com.portoajuda.aplicacao_osc.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

public final class VolunteerDuration {
    public static final long MAX_MINUTES = 59_999_999L;
    private static final BigDecimal MINUTES_PER_HOUR = BigDecimal.valueOf(60);

    private VolunteerDuration() {}

    public static long toMinutes(BigDecimal hours) {
        if (hours == null || hours.signum() < 0) {
            throw new IllegalArgumentException("A duração em horas deve ser não negativa.");
        }
        long minutes = hours.multiply(MINUTES_PER_HOUR)
                .setScale(0, RoundingMode.HALF_UP).longValueExact();
        if (minutes > MAX_MINUTES) {
            throw new IllegalArgumentException("A duração excede a capacidade do campo atual.");
        }
        return minutes;
    }

    public static BigDecimal toHours(long minutes) {
        if (minutes < 0 || minutes > MAX_MINUTES) {
            throw new IllegalArgumentException("A duração em minutos está fora do limite permitido.");
        }
        return BigDecimal.valueOf(minutes).divide(MINUTES_PER_HOUR, 2, RoundingMode.HALF_UP);
    }

    public static String format(BigDecimal hours) {
        return formatMinutes(toMinutes(hours));
    }

    public static String formatMinutes(long minutes) {
        if (minutes < 0) throw new IllegalArgumentException("A duração em minutos deve ser não negativa.");
        return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }
}
