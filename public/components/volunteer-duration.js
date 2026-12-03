const MAX_DURATION_MINUTES = 59_999_999;

export function parseDurationMinutes(value) {
    const match = /^(\d{2,6}):([0-5]\d)$/.exec(String(value ?? ""));
    if (!match) return null;
    const minutes = Number(match[1]) * 60 + Number(match[2]);
    return minutes <= MAX_DURATION_MINUTES ? minutes : null;
}

export function durationMinutesToHours(minutes) {
    if (!Number.isSafeInteger(minutes) || minutes < 0 || minutes > MAX_DURATION_MINUTES) return null;
    return Math.floor((minutes * 100 + 30) / 60) / 100;
}

export function durationHoursToMinutes(hours) {
    if (hours == null || (typeof hours === "string" && !hours.trim())
            || !Number.isFinite(Number(hours)) || Number(hours) < 0) return null;
    const cents = Math.round(Number(hours) * 100);
    if (!Number.isSafeInteger(cents)) return null;
    const minutes = Math.floor((cents * 60 + 50) / 100);
    return minutes <= MAX_DURATION_MINUTES ? minutes : null;
}

export function formatDurationMinutes(minutes) {
    if (!Number.isSafeInteger(minutes) || minutes < 0) return null;
    const hours = Math.floor(minutes / 60);
    return `${String(hours).padStart(2, "0")}:${String(minutes % 60).padStart(2, "0")}`;
}

export function formatDurationHours(hours) {
    const minutes = durationHoursToMinutes(hours);
    return minutes == null ? null : formatDurationMinutes(minutes);
}

export function durationValidationMessage(value) {
    if (value === "") return "Informe as horas realizadas no formato HH:mm.";
    const minutes = parseDurationMinutes(value);
    if (minutes == null) return "Use o formato HH:mm, com minutos entre 00 e 59.";
    if (minutes === 0) return "Informe pelo menos um minuto trabalhado.";
    return "";
}
