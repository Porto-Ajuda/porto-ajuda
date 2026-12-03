export function calcularRecorte({ sourceWidth, sourceHeight, aspectRatio = 1, zoom = 1, panX = 0, panY = 0, viewWidth, fit = "cover" }) {
    if (![sourceWidth, sourceHeight, aspectRatio, viewWidth].every(value => Number.isFinite(value) && value > 0)) {
        throw new TypeError("Dimensões de recorte inválidas.");
    }
    const safeZoom = Math.max(1, Math.min(3, Number(zoom) || 1));
    const viewHeight = viewWidth / aspectRatio;
    const contain = fit === "contain";
    const baseScale = contain
        ? Math.min(viewWidth / sourceWidth, viewHeight / sourceHeight, 1)
        : Math.max(viewWidth / sourceWidth, viewHeight / sourceHeight);
    const scale = baseScale * safeZoom;
    const drawnWidth = sourceWidth * scale;
    const drawnHeight = sourceHeight * scale;
    const maxPanX = contain
        ? Math.abs(drawnWidth - viewWidth) / 2
        : Math.max(0, (drawnWidth - viewWidth) / 2);
    const maxPanY = contain
        ? Math.abs(drawnHeight - viewHeight) / 2
        : Math.max(0, (drawnHeight - viewHeight) / 2);
    const offsetX = Math.max(-maxPanX, Math.min(maxPanX, Number(panX) || 0));
    const offsetY = Math.max(-maxPanY, Math.min(maxPanY, Number(panY) || 0));
    if (contain) {
        const left = (viewWidth - drawnWidth) / 2 + offsetX;
        const top = (viewHeight - drawnHeight) / 2 + offsetY;
        const x = Math.max(0, -left / scale);
        const y = Math.max(0, -top / scale);
        const right = Math.min(sourceWidth, (viewWidth - left) / scale);
        const bottom = Math.min(sourceHeight, (viewHeight - top) / scale);
        const outputScale = Math.min(1, 1600 / Math.max(viewWidth / scale, viewHeight / scale));
        return {
            x, y, width: Math.max(0, right - x), height: Math.max(0, bottom - y),
            scale, panX: offsetX, panY: offsetY,
            outputWidth: Math.max(1, Math.round((viewWidth / scale) * outputScale)),
            outputHeight: Math.max(1, Math.round((viewHeight / scale) * outputScale)),
            outputX: (left / scale) * outputScale,
            outputY: (top / scale) * outputScale,
            outputImageWidth: sourceWidth * outputScale,
            outputImageHeight: sourceHeight * outputScale
        };
    }
    const x = Math.max(0, Math.min(sourceWidth, ((drawnWidth - viewWidth) / 2 - offsetX) / scale));
    const y = Math.max(0, Math.min(sourceHeight, ((drawnHeight - viewHeight) / 2 - offsetY) / scale));
    const width = Math.min(sourceWidth - x, viewWidth / scale);
    const height = Math.min(sourceHeight - y, viewHeight / scale);
    const outputScale = Math.min(1, 1600 / Math.max(width, height));
    return {
        x, y, width, height, scale, panX: offsetX, panY: offsetY,
        outputWidth: Math.max(1, Math.round(width * outputScale)),
        outputHeight: Math.max(1, Math.round(height * outputScale))
    };
}

export function formatoSaidaImagem(sourceType, { preserveTransparency = false } = {}) {
    return sourceType === "image/png" || preserveTransparency
        ? { mimeType: "image/png", extension: "png" }
        : { mimeType: "image/jpeg", extension: "jpg" };
}
