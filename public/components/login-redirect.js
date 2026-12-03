const DESTINOS_PERMITIDOS = new Set([
    "/", "/pages/Porto-Ajuda.html", "/catalogo", "/pages/catalogo.html",
    "/pages/ong-profile.html", "/ong-profile"
]);

export function destinoSeguroAposLogin(search = globalThis.location.search, origin = globalThis.location.origin) {
    const valores = new URLSearchParams(search).getAll("retorno");
    const solicitado = valores.length === 1 ? valores[0] : "";
    if (!solicitado || !solicitado.startsWith("/") || solicitado.startsWith("//") || solicitado.includes("\\")) return "/";
    try {
        const destino = new URL(solicitado, origin);
        if (destino.origin !== origin) return "/";
        if (destino.pathname === "/pages/certificado.html" || destino.pathname === "/pages/certificado") {
            const ids = destino.searchParams.getAll("candidaturaId");
            if (destino.hash || ids.length !== 1 || destino.searchParams.size !== 1
                    || !/^\d{1,10}$/.test(ids[0]) || Number(ids[0]) < 1 || Number(ids[0]) > 2147483647) return "/";
            return `${destino.pathname}?candidaturaId=${ids[0]}`;
        }
        return DESTINOS_PERMITIDOS.has(destino.pathname)
            ? `${destino.pathname}${destino.search}${destino.hash}` : "/";
    } catch {
        return "/";
    }
}
