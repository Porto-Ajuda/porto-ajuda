export function normalizarTextoBusca(valor) {
    return String(valor || "")
        .normalize("NFD")
        .replace(/\p{M}/gu, "")
        .toLocaleLowerCase("pt-BR")
        .replace(/[^\p{L}\p{N}]/gu, "");
}

export function normalizarFraseBusca(valor) {
    return String(valor || "")
        .normalize("NFD")
        .replace(/\p{M}/gu, "")
        .toLocaleLowerCase("pt-BR")
        .replace(/[^\p{L}\p{N}]+/gu, " ")
        .trim()
        .replace(/\s+/gu, " ");
}

export function corresponderTextoBusca(campos, consulta) {
    const entrada = String(consulta ?? "").trim();
    const frase = normalizarFraseBusca(entrada);
    if (!frase) return true;

    const textos = (Array.isArray(campos) ? campos : [campos])
        .map(normalizarFraseBusca)
        .filter(Boolean);
    if (textos.join(" ").includes(frase)) return true;

    const normalizada = entrada.normalize("NFD").replace(/\p{M}/gu, "");
    const temSeparadores = /[^\p{L}\p{N}]/u.test(normalizada);
    const compacta = normalizarTextoBusca(entrada);
    // Compact matching is reserved for long, unseparated queries such as "casadaesperanca".
    if (temSeparadores || compacta.length < 8) return false;

    return textos.some(texto => normalizarTextoBusca(texto).includes(compacta));
}

export function filtrarOngs(ongs, categoriaId, termoBusca) {
    const termo = normalizarTextoBusca(termoBusca);
    const categoria = String(categoriaId || "");
    return (Array.isArray(ongs) ? ongs : []).filter(ong => {
        const categorias = Array.isArray(ong.categorias) ? ong.categorias : [];
        if (categoria && !categorias.includes(categoria)) return false;
        if (!termo) return true;
        const textoBusca = [ong.nome, ong.categoria, ong.categoriasBusca, ong.endereco, ong.descricao]
            .map(normalizarTextoBusca)
            .join("");
        return textoBusca.includes(termo);
    });
}

export function categoriasParaFiltro(ongsElegiveis, taxonomia, categoriaSelecionada = "") {
    const disponiveis = new Set(
        (Array.isArray(ongsElegiveis) ? ongsElegiveis : [])
            .flatMap(ong => Array.isArray(ong.categorias) ? ong.categorias : [])
    );
    const categorias = (Array.isArray(taxonomia) ? taxonomia : [])
        .filter(categoria => disponiveis.has(categoria.id));

    return {
        categorias: [{ id: "", label: "Todos" }, ...categorias],
        categoriaSelecionada: categorias.some(categoria => categoria.id === categoriaSelecionada)
            ? categoriaSelecionada
            : ""
    };
}

export function sincronizarVisibilidadeOngs(ongsVisiveis, cartoes, marcadores, camadaMarcadores) {
    const idsVisiveis = new Set(ongsVisiveis.map(ong => String(ong.id)));

    cartoes.forEach((cartao, id) => {
        cartao.hidden = !idsVisiveis.has(String(id));
    });
    marcadores.forEach((marcador, id) => {
        const deveExibir = idsVisiveis.has(String(id));
        const estaExibido = camadaMarcadores.hasLayer(marcador);
        if (deveExibir && !estaExibido) camadaMarcadores.addLayer(marcador);
        if (!deveExibir && estaExibido) camadaMarcadores.removeLayer(marcador);
    });

    return idsVisiveis;
}
