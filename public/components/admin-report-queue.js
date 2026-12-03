const VALID_TYPES = new Set(["OSC", "POST", "CAMPAIGN"]);
const VALID_STATES = new Set(["PENDING", "ACTIVE", "RESOLVED"]);

export class AdminReportQueueError extends Error {
    constructor(message, status = 0, kind = "request") {
        super(message);
        this.name = "AdminReportQueueError";
        this.status = status;
        this.kind = kind;
    }
}

export function parseAdminReportQueuePage(payload, { offset, limit }) {
    if (!payload || !Array.isArray(payload.itens)
            || !Number.isSafeInteger(payload.totalItens) || payload.totalItens < 0
            || !Number.isSafeInteger(payload.deslocamento) || payload.deslocamento !== offset
            || !Number.isSafeInteger(payload.limite) || payload.limite < 1 || payload.limite > 50
            || payload.itens.length > limit) {
        throw new AdminReportQueueError("A resposta da fila de denúncias está inválida.", 0, "shape");
    }
    if (payload.itens.length === 0 && offset < payload.totalItens) {
        throw new AdminReportQueueError("A fila retornou uma página vazia apesar de haver resultados.", 0, "shape");
    }
    return { ...payload, temProximaPagina: offset + payload.itens.length < payload.totalItens };
}

export async function fetchAdminReportQueuePage({
    apiUrl,
    offset = 0,
    limit = 25,
    tipo = "",
    estado = "PENDING",
    fetcher = globalThis.fetch,
    signal
} = {}) {
    if (!Number.isSafeInteger(offset) || offset < 0 || !Number.isInteger(limit) || limit < 1 || limit > 50
            || (tipo && !VALID_TYPES.has(tipo)) || !VALID_STATES.has(estado)) {
        throw new AdminReportQueueError("Os filtros da fila de denúncias são inválidos.", 0, "request");
    }
    const params = new URLSearchParams({ offset: String(offset), limit: String(limit), estado });
    if (tipo) params.set("tipo", tipo);
    const response = await fetcher(`${apiUrl}/admin/denuncias?${params}`, {
        credentials: "include",
        cache: "no-store",
        headers: { Accept: "application/json" },
        signal
    });
    if (response.status === 401) throw new AdminReportQueueError("Sessão administrativa expirada.", 401, "session");
    if (response.status === 403) throw new AdminReportQueueError("Seu perfil não pode consultar esta fila.", 403, "forbidden");
    if (!response.ok) throw new AdminReportQueueError("Não foi possível carregar a fila de denúncias.", response.status);
    let payload;
    try {
        payload = await response.json();
    } catch {
        throw new AdminReportQueueError("A resposta da fila de denúncias está inválida.", response.status, "shape");
    }
    return parseAdminReportQueuePage(payload, { offset, limit });
}
