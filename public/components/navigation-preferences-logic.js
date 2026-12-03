export const NAVIGATION_PREFERENCE_KEY = "portoAjudaPreferenciaNavegacao";
export const NAVIGATION_PROVIDERS = Object.freeze(["ALWAYS_ASK", "GOOGLE_MAPS", "WAZE", "UBER"]);

export function normalizeNavigationPreference(value) {
  return NAVIGATION_PROVIDERS.includes(value) ? value : "ALWAYS_ASK";
}

export function validNavigationCoordinates(latitude, longitude) {
  const parse = value => {
    if (typeof value === "number") return value;
    if (typeof value !== "string" || !/^[+-]?(?:\d+(?:\.\d*)?|\.\d+)$/.test(value.trim())) return Number.NaN;
    return Number(value);
  };
  const lat = parse(latitude);
  const lon = parse(longitude);
  return Number.isFinite(lat) && Number.isFinite(lon)
    && lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180
    && (lat !== 0 || lon !== 0) ? { latitude: lat, longitude: lon } : null;
}

function destinationParts(destination) {
  if (!destination || typeof destination !== "object") throw new TypeError("Destino inválido.");
  const coords = validNavigationCoordinates(destination.latitude, destination.longitude);
  const address = String(destination.address || "").trim().slice(0, 500);
  const name = String(destination.name || "").trim().slice(0, 200);
  if (!coords && !address) throw new TypeError("O destino não possui coordenadas verificadas nem endereço público válido.");
  return { coords, address, name };
}

export function validateNavigationDestination(destination) { return destinationParts(destination); }

export function buildNavigationUrl(provider, destination, { uberClientId = "" } = {}) {
  const { coords, address, name } = destinationParts(destination);
  const query = coords ? `${coords.latitude},${coords.longitude}` : address || name;
  if (provider === "GOOGLE_MAPS") {
    const url = new URL("https://www.google.com/maps/dir/");
    url.searchParams.set("api", "1");
    url.searchParams.set("destination", query);
    return url.href;
  }
  if (provider === "WAZE") {
    const url = new URL("https://waze.com/ul");
    if (coords) url.searchParams.set("ll", `${coords.latitude},${coords.longitude}`);
    if (name || address) url.searchParams.set("q", [name, address].filter(Boolean).join(", "));
    url.searchParams.set("navigate", "yes");
    return url.href;
  }
  if (provider === "UBER") {
    const clientId = String(uberClientId).trim();
    if (!clientId) throw new Error("A integração com Uber requer o Client ID oficial do aplicativo Porto Ajuda.");
    if (!coords) throw new Error("O Uber exige coordenadas verificadas para definir o destino.");
    const url = new URL("https://m.uber.com/looking");
    url.searchParams.set("client_id", clientId);
    url.searchParams.set("pickup", "my_location");
    url.searchParams.set("drop[0]", JSON.stringify({
      latitude: coords.latitude,
      longitude: coords.longitude,
      ...(name ? { addressLine1: name } : {}),
      ...(address ? { addressLine2: address } : {})
    }));
    return url.href;
  }
  throw new TypeError("Aplicativo de navegação não suportado.");
}
