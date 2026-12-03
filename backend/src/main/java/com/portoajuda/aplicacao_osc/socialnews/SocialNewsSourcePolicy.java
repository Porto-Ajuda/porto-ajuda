package com.portoajuda.aplicacao_osc.socialnews;

import java.net.IDN;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.HashMap;
import java.util.HashSet;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Strict URL allowlist plus DNS pinning for article metadata requests. */
@Component
public final class SocialNewsSourcePolicy {
    private static final Set<String> DEFAULT_ALLOWED_HOSTS = SocialNewsPublisherRegistry.enabled().stream()
            .flatMap(publisher -> publisher.articleHosts().stream()).collect(java.util.stream.Collectors.toUnmodifiableSet());
    private static final Set<String> OFFICIAL_IMAGE_RIGHTS_EVIDENCE_HOSTS = Set.of(
            "pocosdecaldas.mg.gov.br", "servicos.pocosdecaldas.mg.gov.br", "matiasbarbosa.mg.gov.br",
            "www.matiasbarbosa.mg.gov.br", "santarem.pa.gov.br", "www.santarem.pa.gov.br",
            "sesc-se.com.br", "www.sesc-se.com.br", "transparencia-se.sesc.com.br");
    // Exact first-party domains confirmed as municipal portals; this is not a content or image license.
    private static final Map<String, ReferenceSource> DEFAULT_REFERENCE_SOURCES = Map.ofEntries(
            Map.entry("www2.praiagrande.sp.gov.br", new ReferenceSource("www2.praiagrande.sp.gov.br", "Prefeitura de Praia Grande", SourceClass.OFFICIAL_INSTITUTIONAL)),
            Map.entry("www.santos.sp.gov.br", new ReferenceSource("www.santos.sp.gov.br", "Prefeitura de Santos", SourceClass.OFFICIAL_INSTITUTIONAL)),
            Map.entry("www.saovicente.sp.gov.br", new ReferenceSource("www.saovicente.sp.gov.br", "Prefeitura de Sao Vicente", SourceClass.OFFICIAL_INSTITUTIONAL)),
            Map.entry("www.guaruja.sp.gov.br", new ReferenceSource("www.guaruja.sp.gov.br", "Prefeitura de Guaruja", SourceClass.OFFICIAL_INSTITUTIONAL)),
            Map.entry("cubatao.sp.gov.br", new ReferenceSource("cubatao.sp.gov.br", "Prefeitura de Cubatao", SourceClass.OFFICIAL_INSTITUTIONAL)),
            Map.entry("mongagua.sp.gov.br", new ReferenceSource("mongagua.sp.gov.br", "Prefeitura de Mongagua", SourceClass.OFFICIAL_INSTITUTIONAL)),
            Map.entry("www.itanhaem.sp.gov.br", new ReferenceSource("www.itanhaem.sp.gov.br", "Prefeitura de Itanhaem", SourceClass.OFFICIAL_INSTITUTIONAL)),
            Map.entry("www.peruibe.sp.gov.br", new ReferenceSource("www.peruibe.sp.gov.br", "Prefeitura de Peruibe", SourceClass.OFFICIAL_INSTITUTIONAL)),
            Map.entry("bertioga.sp.gov.br", new ReferenceSource("bertioga.sp.gov.br", "Prefeitura de Bertioga", SourceClass.OFFICIAL_INSTITUTIONAL)));
    private final Set<String> allowedHosts;
    private final Map<String, ReferenceSource> referenceSources;
    private final Map<String, VerifiedImageRightsGrant> verifiedImageRightsGrants;

    public SocialNewsSourcePolicy() { this("", ""); }

    public SocialNewsSourcePolicy(String additionalHosts) { this(additionalHosts, ""); }

    @Autowired
    public SocialNewsSourcePolicy(@Value("${app.social-news.authorized-source-hosts:}") String additionalHosts,
            @Value("${app.social-news.verified-image-rights-grants:}") String grantConfiguration) {
        Set<String> hosts = new HashSet<>(DEFAULT_ALLOWED_HOSTS);
        if (additionalHosts != null && !additionalHosts.isBlank()) {
            for (String raw : additionalHosts.split(",")) {
                String host = canonicalHost(raw.strip());
                if (host.isBlank() || isIpLiteral(host) || host.contains("*") || host.endsWith(".")) {
                    throw new IllegalArgumentException("Host adicional de notícias inválido.");
                }
                hosts.add(host);
            }
        }
        this.allowedHosts = Set.copyOf(hosts);
        this.referenceSources = DEFAULT_REFERENCE_SOURCES;
        this.verifiedImageRightsGrants = parseVerifiedImageRightsGrants(grantConfiguration);
    }

    private static final Set<String> TRACKING_KEYS = Set.of(
            "fbclid", "gclid", "mc_cid", "mc_eid", "ref", "referrer", "source", "output");

    @FunctionalInterface
    public interface HostResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    public URI canonicalize(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank() || rawUrl.length() > 2048
                || rawUrl.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("URL inválida.");
        }
        final URI input;
        try {
            input = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException malformed) {
            throw new IllegalArgumentException("URL inválida.");
        }
        if (!"https".equalsIgnoreCase(input.getScheme()) || input.getHost() == null
                || input.getRawUserInfo() != null || (input.getPort() != -1 && input.getPort() != 443)
                || input.getRawFragment() != null && input.getRawFragment().length() > 512) {
            throw new IllegalArgumentException("A fonte deve usar URL HTTPS pública sem credenciais.");
        }
        String host = canonicalHost(input.getHost());
        if (!allowedHosts.contains(host) || isIpLiteral(host)) {
            throw new IllegalArgumentException("Domínio de fonte não autorizado.");
        }
        String path = input.getRawPath();
        if (path == null || path.isBlank()) path = "/";
        if (path.length() > 1500 || path.contains("\\")) {
            throw new IllegalArgumentException("Caminho de fonte inválido.");
        }
        String query = canonicalQuery(input.getRawQuery());
        String result = "https://" + host + path + (query.isBlank() ? "" : "?" + query);
        return URI.create(result);
    }

    /** Validates a manually supplied link. This method never resolves DNS or makes an HTTP request. */
    public URI canonicalizeReferenceUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank() || rawUrl.length() > 2048
                || rawUrl.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("URL invÃ¡lida.");
        }
        final URI input;
        try { input = URI.create(rawUrl.trim()); }
        catch (IllegalArgumentException malformed) { throw new IllegalArgumentException("URL invÃ¡lida."); }
        if (!"https".equalsIgnoreCase(input.getScheme()) || input.getHost() == null
                || input.getRawUserInfo() != null || (input.getPort() != -1 && input.getPort() != 443)
                || !referenceQueryAllowed(input.getHost(), input.getRawQuery()) || input.getRawFragment() != null) {
            throw new IllegalArgumentException("A referÃªncia deve usar HTTPS sem credenciais, consulta ou fragmento.");
        }
        String host = canonicalHost(input.getHost());
        if (!referenceSources.containsKey(host) || isIpLiteral(host)) {
            throw new IllegalArgumentException("Fonte institucional nÃ£o aprovada para referÃªncias manuais.");
        }
        String path = input.getRawPath();
        if (path == null || path.isBlank() || path.length() > 1500 || path.contains("\\") || path.startsWith("//")) {
            throw new IllegalArgumentException("Caminho de referÃªncia invÃ¡lido.");
        }
        return URI.create("https://" + host + path
                + (input.getRawQuery() == null ? "" : "?" + input.getRawQuery()));
    }

    private static boolean referenceQueryAllowed(String host, String query) {
        if (query == null) return true;
        String normalizedHost = canonicalHost(host);
        return "www.santos.sp.gov.br".equals(normalizedHost)
                && query.matches("q=(?:noticia|node)%2[Ff][A-Za-z0-9._~%/-]{1,1000}");
    }

    /** Optional hotlinked image: same reviewed publisher host only, with a separate editorial rights confirmation. */
    public URI canonicalizeReferenceImage(String publisherHost, String rawUrl) {
        URI image = parseReferenceUri(rawUrl, "Imagem invÃ¡lida.");
        String host = canonicalHost(image.getHost());
        if (publisherHost == null || !host.equals(canonicalHost(publisherHost))) {
            throw new IllegalArgumentException("A imagem deve estar hospedada na mesma fonte revisada.");
        }
        String path = image.getRawPath();
        if (path == null || path.isBlank() || path.length() > 1500 || path.contains("\\") || path.startsWith("//")) {
            throw new IllegalArgumentException("Caminho da imagem invÃ¡lido.");
        }
        return URI.create("https://" + host + path);
    }

    private static URI parseReferenceUri(String rawUrl, String message) {
        if (rawUrl == null || rawUrl.isBlank() || rawUrl.length() > 2048
                || rawUrl.codePoints().anyMatch(Character::isISOControl)) throw new IllegalArgumentException(message);
        final URI uri;
        try { uri = URI.create(rawUrl.trim()); }
        catch (IllegalArgumentException malformed) { throw new IllegalArgumentException(message); }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getRawUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443) || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException(message);
        }
        return uri;
    }

    public ReferenceSource referenceSource(String host) {
        if (host == null) return null;
        return referenceSources.get(canonicalHost(host));
    }

    public List<ReferenceSource> referenceSources() {
        return referenceSources.values().stream().sorted(java.util.Comparator.comparing(ReferenceSource::sourceName)).toList();
    }

    public List<InetAddress> resolvePublicAddresses(String host, HostResolver resolver) throws UnknownHostException {
        String normalized = canonicalHost(host);
        if (!allowedHosts.contains(normalized) || isIpLiteral(normalized)) {
            throw new UnknownHostException("Domínio de fonte não autorizado.");
        }
        InetAddress[] addresses = resolver.resolve(normalized);
        if (addresses == null || addresses.length == 0 || addresses.length > 16
                || Arrays.stream(addresses).anyMatch(SocialNewsSourcePolicy::isUnsafeAddress)) {
            throw new UnknownHostException("A fonte resolveu para endereço não público.");
        }
        return List.of(addresses);
    }

    public List<InetAddress> resolvePublicImageAddresses(String host, HostResolver resolver) throws UnknownHostException {
        String normalized = canonicalHost(host);
        if (!(allowedHosts.contains(normalized) || "imagens.ebc.com.br".equals(normalized)) || isIpLiteral(normalized)) {
            throw new UnknownHostException("Domínio de imagem não autorizado.");
        }
        InetAddress[] addresses = resolver.resolve(normalized);
        if (addresses == null || addresses.length == 0 || addresses.length > 16
                || Arrays.stream(addresses).anyMatch(SocialNewsSourcePolicy::isUnsafeAddress)) {
            throw new UnknownHostException("A imagem resolveu para endereço não público.");
        }
        return List.of(addresses);
    }

    public String sourceName(String host) {
        String normalized = canonicalHost(host);
        ReferenceSource reference = referenceSources.get(normalized);
        if (reference != null) return reference.sourceName();
        SocialNewsPublisherRegistry.Publisher publisher = SocialNewsPublisherRegistry.byArticleHost(normalized);
        if (publisher != null) return publisher.displayName();
        if (normalized.equals("agenciabrasil.ebc.com.br")) return "Agência Brasil";
        if (normalized.endsWith("santos.sp.gov.br")) return "Prefeitura de Santos";
        if (normalized.endsWith("saovicente.sp.gov.br")) return "Prefeitura de São Vicente";
        if (normalized.endsWith("praiagrande.sp.gov.br")) return "Prefeitura de Praia Grande";
        if (normalized.endsWith("guaruja.sp.gov.br")) return "Prefeitura de Guarujá";
        if (normalized.endsWith("cubatao.sp.gov.br")) return "Prefeitura de Cubatão";
        if (normalized.endsWith("bertioga.sp.gov.br")) return "Prefeitura de Bertioga";
        if (normalized.endsWith("mongagua.sp.gov.br")) return "Prefeitura de Mongaguá";
        if (normalized.endsWith("itanhaem.sp.gov.br")) return "Prefeitura de Itanhaém";
        if (normalized.endsWith("peruibe.sp.gov.br")) return "Prefeitura de Peruíbe";
        if (normalized.equals("g1.globo.com")) return "G1 Santos e Região";
        if (normalized.endsWith("atribuna.com.br")) return "A Tribuna";
        if (normalized.endsWith("diariodolitoral.com.br")) return "Diário do Litoral";
        if (normalized.endsWith("santaceciliatv.com.br")) return "Santa Cecília TV";
        return normalized;
    }

    public Set<String> allowedHosts() { return allowedHosts; }
    /** Host permission alone is not a content-reuse license. */
    public boolean permitsExcerptReuse(String host) {
        SocialNewsPublisherRegistry.Publisher publisher = SocialNewsPublisherRegistry.byArticleHost(canonicalHost(host));
        return publisher != null && "LICENSED_REPRODUCTION".equals(publisher.publicationMode());
    }
    public boolean permitsFeed(String rawFeedUrl) {
        if (rawFeedUrl == null) return false;
        try {
            URI canonical = canonicalize(rawFeedUrl);
            SocialNewsPublisherRegistry.Publisher publisher = SocialNewsPublisherRegistry.byFeed(canonical.toString());
            return publisher != null && publisher.enabled() && publisher.feedUrls().contains(canonical.toString());
        } catch (IllegalArgumentException invalid) { return false; }
    }
    public boolean requiresNonCommercialReuseConfirmation(String host) {
        return "agenciabrasil.ebc.com.br".equals(canonicalHost(host));
    }
    public URI canonicalizeArticleImageUrl(String articleHost, SocialNewsImageCandidate image) {
        if (image == null || image.url() == null || image.url().isBlank() || image.url().length() > 2048
                || image.url().codePoints().anyMatch(Character::isISOControl)
                || articleHost == null || !"agenciabrasil.ebc.com.br".equals(canonicalHost(articleHost))) {
            throw new IllegalArgumentException("IMAGE_URL_INVALID");
        }
        final URI uri;
        try { uri = URI.create(image.url().trim()); }
        catch (IllegalArgumentException malformed) { throw new IllegalArgumentException("IMAGE_URL_INVALID"); }
        String imageHost = uri.getHost() == null ? "" : canonicalHost(uri.getHost());
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null
                || uri.getPort() != -1 && uri.getPort() != 443 || uri.getRawFragment() != null
                || uri.getRawPath() == null || uri.getRawPath().isBlank()) {
            throw new IllegalArgumentException("IMAGE_URL_INVALID");
        }
        if (imageHost.equals(canonicalHost(articleHost)) && allowedHosts.contains(imageHost)) return uri;
        if ("imagens.ebc.com.br".equals(imageHost)
                && Set.of("article-figure", "rss-media", "json-ld").contains(image.extractionSource())) {
            String path = java.net.URLDecoder.decode(uri.getRawPath(), java.nio.charset.StandardCharsets.UTF_8);
            String normalized = path.toLowerCase(Locale.ROOT);
            if (normalized.contains("https://agenciabrasil.ebc.com.br/sites/default/files/")
                    && normalized.matches("(?s).*\\.(?:jpe?g|png|webp|avif)$")) return uri;
        }
        throw new IllegalArgumentException("IMAGE_HOST_NOT_APPROVED_FOR_ARTICLE");
    }
    public ImageAuthorization authorizeArticleImage(String articleHost, SocialNewsImageCandidate image,
            boolean nonCommercialReuseConfirmed) {
        if (!nonCommercialReuseConfirmed) return ImageAuthorization.rejected("NONCOMMERCIAL_REUSE_NOT_CONFIRMED");
        if (image == null || articleHost == null || !"agenciabrasil.ebc.com.br".equals(canonicalHost(articleHost))
                || !allowedHosts.contains(canonicalHost(articleHost))) return ImageAuthorization.rejected("SOURCE_IMAGE_POLICY_UNVERIFIED");
        final URI url;
        try { url = canonicalizeArticleImageUrl(articleHost, image); }
        catch (IllegalArgumentException invalid) { return ImageAuthorization.rejected(invalid.getMessage()); }
        VerifiedImageRightsGrant explicitGrant = verifiedImageRightsGrants.get(url.toString());
        if (explicitGrant != null && explicitGrant.matches(articleHost, image)) {
            return new ImageAuthorization(true, url.toString(),
                    "Verified image license: " + explicitGrant.license() + "; official evidence: "
                            + explicitGrant.evidenceUrl() + "; original photographic credit preserved.");
        }
        String author = image.author() == null ? "" : SocialNewsTaxonomy.normalize(image.author());
        String credit = image.credit() == null ? "" : SocialNewsTaxonomy.normalize(image.credit());
        String attribution = author + " " + credit;
        if (attribution.isBlank()) return ImageAuthorization.rejected("IMAGE_ATTRIBUTION_MISSING");
        if (java.util.regex.Pattern.compile("\\b(reuters|afp|agencia france presse|associated press|efe|dpa|xinhua|lusa|direitos reservados)\\b")
                .matcher(attribution).find()) return ImageAuthorization.rejected("PARTNER_RESTRICTED_IMAGE");
        if (java.util.regex.Pattern.compile("\\b(divulgacao|arquivo pessoal|foto cedida|imagem cedida)\\b")
                .matcher(attribution).find()) return ImageAuthorization.rejected("IMAGE_RIGHTS_UNCLEAR");
        if (!attribution.contains("agencia brasil")) return ImageAuthorization.rejected("THIRD_PARTY_CREDIT_NOT_AUTHORIZED");
        return new ImageAuthorization(true, url.toString(),
                "EBC/Agência Brasil: uso não comercial com crédito; autoria/crédito desta imagem identifica Agência Brasil. "
                + "Política: https://agenciabrasil.ebc.com.br/sobre; fotos de parceiros/agências foram excluídas.");
    }
    private Map<String, VerifiedImageRightsGrant> parseVerifiedImageRightsGrants(String configuration) {
        if (configuration == null || configuration.isBlank()) return Map.of();
        Map<String, VerifiedImageRightsGrant> grants = new HashMap<>();
        for (String rawGrant : configuration.split(";")) {
            String[] fields = rawGrant.strip().split("\\|", -1);
            if (fields.length != 6) throw new IllegalArgumentException("SOCIAL_NEWS_IMAGE_RIGHTS_GRANT_INVALID");
            String articleHost = canonicalHost(fields[0]);
            String author = fields[2].equals("-") ? null : fields[2];
            String credit = fields[3].equals("-") ? null : fields[3];
            String license = fields[5].strip();
            if (!allowedHosts.contains(articleHost) || credit == null || credit.isBlank()
                    || !Set.of("CC0", "CC_BY", "CC_BY_SA", "CC_BY_NC", "EXPLICIT_NONCOMMERCIAL").contains(license)) {
                throw new IllegalArgumentException("SOCIAL_NEWS_IMAGE_RIGHTS_GRANT_INVALID");
            }
            SocialNewsImageCandidate identity = new SocialNewsImageCandidate(fields[1].strip(), author, credit, null, "article-figure");
            URI imageUri = canonicalizeArticleImageUrl(articleHost, identity);
            URI evidenceUri = validateOfficialImageRightsEvidenceUrl(fields[4].strip());
            VerifiedImageRightsGrant grant = new VerifiedImageRightsGrant(articleHost, imageUri.toString(), author,
                    credit, evidenceUri.toString(), license);
            if (grants.putIfAbsent(imageUri.toString(), grant) != null) {
                throw new IllegalArgumentException("SOCIAL_NEWS_IMAGE_RIGHTS_GRANT_DUPLICATE");
            }
        }
        return Map.copyOf(grants);
    }

    private static URI validateOfficialImageRightsEvidenceUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank() || rawUrl.length() > 2048
                || rawUrl.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("SOCIAL_NEWS_IMAGE_RIGHTS_EVIDENCE_URL_INVALID");
        }
        URI uri;
        try { uri = URI.create(rawUrl).normalize(); }
        catch (IllegalArgumentException invalid) { throw new IllegalArgumentException("SOCIAL_NEWS_IMAGE_RIGHTS_EVIDENCE_URL_INVALID"); }
        String host = uri.getHost() == null ? "" : canonicalHost(uri.getHost());
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null
                || uri.getPort() != -1 && uri.getPort() != 443 || uri.getRawPath() == null || uri.getRawPath().isBlank()
                || !OFFICIAL_IMAGE_RIGHTS_EVIDENCE_HOSTS.contains(host)) {
            throw new IllegalArgumentException("SOCIAL_NEWS_IMAGE_RIGHTS_EVIDENCE_URL_NOT_OFFICIAL");
        }
        return uri;
    }

    private record VerifiedImageRightsGrant(String articleHost, String imageUrl, String author,
            String credit, String evidenceUrl, String license) {
        boolean matches(String actualArticleHost, SocialNewsImageCandidate image) {
            return articleHost.equals(canonicalHost(actualArticleHost)) && imageUrl.equals(image.url())
                    && java.util.Objects.equals(author, image.author()) && java.util.Objects.equals(credit, image.credit());
        }
    }

    public record ImageAuthorization(boolean authorized, String imageUrl, String evidence) {
        static ImageAuthorization rejected(String reason) { return new ImageAuthorization(false, null, reason); }
    }
    public PublicationMode publicationMode(String host) {
        if (host == null) return null;
        String normalized = canonicalHost(host);
        SocialNewsPublisherRegistry.Publisher publisher = SocialNewsPublisherRegistry.byArticleHost(normalized);
        if (publisher != null && allowedHosts.contains(normalized)) return PublicationMode.valueOf(publisher.publicationMode());
        if (referenceSources.containsKey(normalized)) return PublicationMode.REFERENCE_ONLY;
        return null;
    }
    public SourceClass sourceClass(String host) {
        if (host == null) return SourceClass.PROHIBITED;
        String normalized = canonicalHost(host);
        SocialNewsPublisherRegistry.Publisher publisher = SocialNewsPublisherRegistry.byArticleHost(normalized);
        if (publisher != null && allowedHosts.contains(normalized)) return SourceClass.LICENSED_JOURNALISTIC;
        ReferenceSource reference = referenceSources.get(normalized);
        return reference == null ? SourceClass.PROHIBITED : reference.sourceClass();
    }

    public enum SourceClass { OFFICIAL_INSTITUTIONAL, LICENSED_JOURNALISTIC, MANUALLY_CURATED, PROHIBITED }
    public enum PublicationMode { LICENSED_REPRODUCTION, REFERENCE_ONLY }
    public enum SubmissionMethod { RSS_ATOM, MANUAL_EDITORIAL }
    public record ReferenceSource(String host, String sourceName, SourceClass sourceClass) {}

    public static boolean isUnsafeAddress(InetAddress address) {
        if (address == null || address.isAnyLocalAddress() || address.isLoopbackAddress()
                || address.isLinkLocalAddress() || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address) {
            int a = bytes[0] & 0xff, b = bytes[1] & 0xff;
            return a == 0 || a == 10 || a == 127 || a >= 224
                    || (a == 100 && b >= 64 && b <= 127)
                    || (a == 169 && b == 254)
                    || (a == 172 && b >= 16 && b <= 31)
                    || (a == 192 && (b == 0 || b == 168))
                    || (a == 198 && (b == 18 || b == 19 || b == 51))
                    || (a == 203 && b == 0);
        }
        if (address instanceof Inet6Address) {
            int first = bytes[0] & 0xff;
            int second = bytes[1] & 0xff;
            return (first & 0xfe) == 0xfc || first == 0xff
                    || (first == 0x20 && second == 0x01 && (bytes[2] & 0xff) == 0x0d
                    && (bytes[3] & 0xff) == 0xb8)
                    || isIpv4MappedPrivate(bytes);
        }
        return true;
    }

    private static boolean isIpv4MappedPrivate(byte[] bytes) {
        for (int index = 0; index < 10; index++) if (bytes[index] != 0) return false;
        if ((bytes[10] & 0xff) != 0xff || (bytes[11] & 0xff) != 0xff) return false;
        try {
            return isUnsafeAddress(InetAddress.getByAddress(Arrays.copyOfRange(bytes, 12, 16)));
        } catch (UnknownHostException impossible) {
            return true;
        }
    }

    private static String canonicalHost(String input) {
        try {
            return IDN.toASCII(input, IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Domínio inválido.");
        }
    }

    private static boolean isIpLiteral(String host) {
        return host.indexOf(':') >= 0 || host.matches("[0-9.]+");
    }

    private static String canonicalQuery(String query) {
        if (query == null || query.isBlank()) return "";
        return java.util.Arrays.stream(query.split("&"))
                .filter(part -> !part.isBlank())
                .filter(part -> {
                    String rawKey = part.split("=", 2)[0];
                    String key = URLDecoder.decode(rawKey, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                    return !key.startsWith("utm_") && !TRACKING_KEYS.contains(key);
                })
                .map(part -> {
                    String[] pair = part.split("=", 2);
                    String key = URLDecoder.decode(pair[0], StandardCharsets.UTF_8);
                    String value = pair.length == 2 ? URLDecoder.decode(pair[1], StandardCharsets.UTF_8) : "";
                    return URLEncoder.encode(key, StandardCharsets.UTF_8).replace("+", "%20")
                            + (pair.length == 2 ? "=" + URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20") : "");
                })
                .sorted()
                .collect(java.util.stream.Collectors.joining("&"));
    }
}
