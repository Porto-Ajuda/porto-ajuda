package com.portoajuda.aplicacao_osc.socialnews;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import javax.swing.text.MutableAttributeSet;
import javax.swing.text.html.HTML;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.parser.ParserDelegator;
import org.springframework.stereotype.Component;

@Component
public class ArticlePageMetadataParser {
    private final JsonMapper mapper;

    public ArticlePageMetadataParser(JsonMapper mapper) {
        this.mapper = mapper;
    }
    public ArticlePageMetadata parse(String html) {
        return parse(html, null);
    }
    public ArticlePageMetadata parse(String html, String articleUrl) {
        if (html == null || html.isBlank() || html.length() > 1_000_000) throw new IllegalArgumentException("SOURCE_HTML_INVALID");
        Capture capture = new Capture();
        try { new ParserDelegator().parse(new StringReader(html), capture, true); }
        catch (IOException malformed) { throw new IllegalArgumentException("SOURCE_HTML_INVALID"); }
        var jsonScripts = java.util.regex.Pattern.compile("(?is)<script\\b[^>]*type\\s*=\\s*(['\\\"])application/ld\\+json\\1[^>]*>(.*?)</script\\s*>").matcher(html);
        while (jsonScripts.find() && capture.jsonLd.size() < 30) capture.jsonLd.add(jsonScripts.group(2));
        for (String json : capture.jsonLd) try { collect(mapper.readTree(json), capture); }
        catch (Exception ignored) { /* Invalid publisher metadata is not date evidence. */ }
        List<SocialNewsImageCandidate> images = new ArrayList<>();
        String publisherArticleMarkup = extractPrimaryContent(html);
        if (!publisherArticleMarkup.isBlank()) images.addAll(figureImages(publisherArticleMarkup));
        images.addAll(capture.images);
        images = normalizeImages(images, articleUrl);
        String articleText = extractPrimaryContent(html);
        if (articleText.length() >= 80) {
            Capture primary = new Capture();
            try { new ParserDelegator().parse(new StringReader(articleText), primary, true); }
            catch (IOException malformed) { articleText = ""; }
            articleText = primary.visible.toString().replaceAll("\\s+", " ").trim();
        }
        if (articleText.length() < 80) articleText = capture.articleVisible.toString().replaceAll("\\s+", " ").trim();
        String visibleText = (articleText.length() >= 80 ? articleText : capture.visible.toString()).replaceAll("\\s+", " ").trim();
        return new ArticlePageMetadata(first(capture.jsonTitles, capture.ogTitle, capture.title.toString()),
                first(java.util.Arrays.asList(capture.ogDescription, capture.description), null, null),
                capture.dates.stream().distinct().toList(), visibleText,
                displayedPublicationDate(capture.visible.toString().replaceAll("\\s+", " ").trim()), images);
    }

    private static List<String> displayedPublicationDate(String text) {
        var matcher = java.util.regex.Pattern.compile("(?i)Publicado\\s+em\\s+(\\d{1,2}/\\d{1,2}/\\d{4})\\s*[-,]\\s*(\\d{1,2}:\\d{2})").matcher(text);
        if (!matcher.find()) return List.of();
        try {
            LocalDateTime local = LocalDateTime.parse(matcher.group(1) + " - " + matcher.group(2),
                    DateTimeFormatter.ofPattern("d/M/uuuu - H:mm", Locale.ROOT));
            return List.of(local.atZone(ZoneId.of("America/Sao_Paulo")).toInstant().toString());
        } catch (DateTimeParseException invalid) { return List.of(); }
    }

    private static String extractPrimaryContent(String html) {
        String drupalNode = extractTagContent(html, "div", opening -> java.util.regex.Pattern
                .compile("(?i)class\\s*=\\s*['\"][^'\"]*\\bnode-conteudo\\b[^'\"]*['\"]")
                .matcher(opening).find());
        if (drupalNode.length() >= 80) return drupalNode;
        String drupalBody = extractTagContent(html, "div", opening -> java.util.regex.Pattern
                .compile("(?i)class\\s*=\\s*['\"][^'\"]*\\bfield--name-body\\b[^'\"]*['\"]")
                .matcher(opening).find());
        if (drupalBody.length() >= 80) return drupalBody;
        String article = extractTagContent(html, "article", opening -> true);
        if (article.length() >= 80) return article;
        String div = extractTagContent(html, "div", opening -> java.util.regex.Pattern
                .compile("(?i)class\\s*=\\s*['\"][^'\"]*(?:conteudo-noticia|article-body|article-content)[^'\"]*['\"]")
                .matcher(opening).find());
        return div.length() >= 80 ? div : article;
    }

    private static String extractTagContent(String html, String tag, java.util.function.Predicate<String> openingPredicate) {
        var openingTags = java.util.regex.Pattern.compile("(?is)<" + tag + "\\b[^>]*>").matcher(html);
        var tokens = java.util.regex.Pattern.compile("(?is)<(/?)" + tag + "\\b[^>]*>");
        while (openingTags.find()) {
            String opening = openingTags.group();
            if (!openingPredicate.test(opening)) continue;
            int depth = 1;
            var token = tokens.matcher(html);
            token.region(openingTags.end(), html.length());
            while (token.find()) {
                boolean closing = "/".equals(token.group(1));
                boolean selfClosing = token.group().matches("(?s).*?/\\s*>");
                if (closing) depth--;
                else if (!selfClosing) depth++;
                if (depth == 0) return html.substring(openingTags.end(), token.start());
            }
        }
        return "";
    }

    private static void collect(JsonNode node, Capture capture) {
        if (node == null) return;
        if (node.isArray()) { node.forEach(item -> collect(item, capture)); return; }
        if (!node.isObject()) return;
        if (articleType(node.get("@type"))) {
            add(node.path("datePublished").asText(null), capture.dates);
            add(node.path("headline").asText(null), capture.jsonTitles);
        }
        JsonNode image = node.get("image");
        if (image != null) collectImageNode(image, null, capture.images);
        for (Map.Entry<String, JsonNode> field : node.properties()) collect(field.getValue(), capture);
    }
    private static void collectImageNode(JsonNode node, String author, List<SocialNewsImageCandidate> result) {
        if (node == null || node.isNull()) return;
        if (node.isArray()) { node.forEach(child -> collectImageNode(child, author, result)); return; }
        if (node.isTextual()) { addImage(result, node.asText(), author, null, null, "json-ld"); return; }
        if (node.isObject()) {
            String url = firstText(node, "url", "contentUrl", "thumbnailUrl");
            String imageAuthor = firstText(node, "author", "creator");
            if (imageAuthor == null) imageAuthor = author;
            addImage(result, url, imageAuthor, firstText(node, "creditText", "copyrightNotice"), firstText(node, "caption", "description"), "json-ld");
        }
    }
    private static String firstText(JsonNode node, String... names) {
        for (String name : names) {
            JsonNode value = node.get(name);
            if (value == null) continue;
            if (value.isTextual() && !value.asText().isBlank()) return value.asText();
            if (value.isObject()) {
                String nested = firstText(value, "name", "url");
                if (nested != null) return nested;
            }
            if (value.isArray() && !value.isEmpty()) {
                JsonNode first = value.get(0);
                if (first.isTextual()) return first.asText();
                if (first.isObject()) { String nested = firstText(first, "name", "url"); if (nested != null) return nested; }
            }
        }
        return null;
    }
    private static List<SocialNewsImageCandidate> figureImages(String html) {
        List<SocialNewsImageCandidate> result = new ArrayList<>();
        var figures = java.util.regex.Pattern.compile("(?is)<figure\\b([^>]*)>(.*?)</figure\\s*>").matcher(html);
        while (figures.find() && result.size() < 20) {
            String figureAttrs = figures.group(1), body = figures.group(2);
            if (figureAttrs.matches("(?is).*(?:logo|advert|promo|related|recommend|share|social).*") ) continue;
            var img = java.util.regex.Pattern.compile("(?is)<img\\b([^>]*)>").matcher(body);
            if (!img.find()) continue;
            String attrs = img.group(1);
            if (attrs.matches("(?is).*(?:logo|advert|promo|avatar|tracking|pixel|recommend|related).*") ) continue;
            String url = htmlAttr(attrs, "data-echo");
            if (url == null) url = htmlAttr(attrs, "data-src");
            if (url == null) url = htmlAttr(attrs, "data-original");
            if (url == null) url = htmlAttr(attrs, "src");
            if (url != null && url.endsWith("/loading_v2.gif")) continue;
            String imageTitle = htmlAttr(attrs, "title");
            String imageAlt = htmlAttr(attrs, "alt");
            String credit = extractFigureCredit(body);
            String altPhotographer = photographerFromText(imageAlt);
            String creditPhotographer = photographerFromText(credit);
            String author = firstNonBlank(hasAgencyAttribution(altPhotographer) ? altPhotographer : null,
                    hasAgencyAttribution(creditPhotographer) ? creditPhotographer : null,
                    hasAgencyAttribution(imageTitle) ? imageTitle : null,
                    hasAgencyAttribution(credit) ? stripCopyrightMark(credit) : null);
            if ((credit == null || credit.isBlank()) && hasAgencyAttribution(imageTitle)) credit = imageTitle;
            addImage(result, url, author, credit, stripPhotographerSuffix(imageAlt), "article-figure");
        }
        return result;
    }
    private static String extractFigureCredit(String body) {
        var caption = java.util.regex.Pattern.compile("(?is)<figcaption\\b[^>]*>(.*?)</figcaption\\s*>").matcher(body);
        if (caption.find()) return stripTags(caption.group(1));
        var drupalCredit = java.util.regex.Pattern.compile("(?is)<([a-z0-9]+)\\b[^>]*class\\s*=\\s*(['\\\"])[^'\\\"]*(?:credito-foto|field--name-field-foto-credito|field--name-field-image-credit)[^'\\\"]*\\2[^>]*>(.*?)</\\1\\s*>").matcher(body);
        return drupalCredit.find() ? stripTags(drupalCredit.group(3)) : null;
    }
    private static String photographerFromText(String value) {
        if (value == null || value.isBlank()) return null;
        var matcher = java.util.regex.Pattern.compile("(?i)\\bFoto\\s*:\\s*(.+)$").matcher(value);
        return matcher.find() ? matcher.group(1).trim().split("[|;\\p{Pd}]", 2)[0].trim() : null;
    }
    private static String stripPhotographerSuffix(String value) {
        if (value == null || value.isBlank()) return null;
        String result = value.replaceFirst("(?i)\\s*\\bFoto\\s*:\\s*[^|;\\p{Pd}]+$", "").trim();
        return result.isBlank() ? null : result;
    }
    private static String stripCopyrightMark(String value) {
        if (value == null) return null;
        String result = value.trim();
        if (result.startsWith(String.valueOf((char) 169))) result = result.substring(1).trim();
        if (result.regionMatches(true, 0, "&copy;", 0, 6)) result = result.substring(6).trim();
        if (result.startsWith("&#169;")) result = result.substring(6).trim();
        return result.isBlank() ? null : result;
    }
    private static String firstNonBlank(String... values) {
        for (String value : values) if (value != null && !value.isBlank()) return value.trim();
        return null;
    }
    private static boolean hasAgencyAttribution(String value) {
        return value != null && SocialNewsTaxonomy.normalize(value).contains("agencia brasil");
    }
    private static String htmlAttr(String attrs, String name) {
        var matcher = java.util.regex.Pattern.compile("(?is)\\b" + name + "\\s*=\\s*(['\\\"])(.*?)\\1").matcher(attrs);
        return matcher.find() ? matcher.group(2).replace("&amp;", "&").replace("&quot;", String.valueOf((char) 34)).trim() : null;
    }
    private static String stripTags(String text) {
        return text == null ? null : text.replaceAll("(?is)<[^>]*>", " ").replace("&amp;", "&")
                .replace("&nbsp;", " ").replace("&copy;", String.valueOf((char) 169))
                .replace("&#169;", String.valueOf((char) 169)).replaceAll("\\s+", " ").trim();
    }
    private static void addImage(List<SocialNewsImageCandidate> result, String url, String author, String credit, String caption) {
        addImage(result, url, author, credit, caption, "metadata");
    }
    private static void addImage(List<SocialNewsImageCandidate> result, String url, String author, String credit,
            String caption, String extractionSource) {
        if (url == null || url.isBlank() || url.length() > 2048 || result.size() >= 20) return;
        SocialNewsImageCandidate image = new SocialNewsImageCandidate(url.trim(), boundNullable(author, 250),
                boundNullable(credit, 500), boundNullable(caption, 800), extractionSource);
        if (result.stream().noneMatch(existing -> existing.url().equals(image.url()))) result.add(image);
    }
    private static String boundNullable(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String clean = stripTags(value);
        return clean.length() > max ? clean.substring(0, max) : clean;
    }
    private static List<SocialNewsImageCandidate> normalizeImages(List<SocialNewsImageCandidate> images, String base) {
        if (base == null) return images.stream().limit(20).toList();
        java.net.URI baseUri;
        try { baseUri = java.net.URI.create(base); } catch (IllegalArgumentException invalid) { return List.of(); }
        List<SocialNewsImageCandidate> result = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (SocialNewsImageCandidate image : images) try {
            java.net.URI resolved = baseUri.resolve(image.url());
            if (!"https".equalsIgnoreCase(resolved.getScheme()) || resolved.getHost() == null || resolved.getRawUserInfo() != null
                    || resolved.getPort() != -1 && resolved.getPort() != 443 || resolved.getRawFragment() != null) continue;
            String identity = imageIdentity(resolved);
            if (seen.add(identity)) result.add(new SocialNewsImageCandidate(resolved.toString(), image.author(),
                    image.credit(), image.caption(), image.extractionSource()));
            if (result.size() == 20) break;
        } catch (RuntimeException ignored) { }
        return List.copyOf(result);
    }
    private static String imageIdentity(java.net.URI image) {
        if ("imagens.ebc.com.br".equalsIgnoreCase(image.getHost())) {
            var embedded = java.util.regex.Pattern.compile("(?i)(https://agenciabrasil\\.ebc\\.com\\.br/sites/default/files/[^?]+)")
                    .matcher(image.getRawPath() == null ? "" : image.getRawPath());
            if (embedded.find()) return embedded.group(1);
        }
        return image.toString();
    }
    private static boolean articleType(JsonNode type) {
        if (type == null) return false;
        if (type.isTextual()) return type.asText().toLowerCase(Locale.ROOT).contains("article");
        if (type.isArray()) for (JsonNode item : type) if (articleType(item)) return true;
        return false;
    }
    private static String first(List<String> values, String second, String third) {
        for (String value : values) if (value != null && !value.isBlank()) return bound(value, 1200);
        if (second != null && !second.isBlank()) return bound(second, 1200);
        return third == null || third.isBlank() ? null : bound(third, 1200);
    }
    private static String bound(String value, int max) { String clean = value.replaceAll("\\s+", " ").trim(); return clean.length() > max ? clean.substring(0, max) : clean; }
    private static void add(String value, List<String> target) { if (value != null && !value.isBlank() && value.length() <= 200) target.add(value.trim()); }

    private static final class Capture extends HTMLEditorKit.ParserCallback {
        final List<String> dates = new ArrayList<>(), jsonLd = new ArrayList<>(), jsonTitles = new ArrayList<>();
        final StringBuilder visible = new StringBuilder(), articleVisible = new StringBuilder(), primaryContent = new StringBuilder(), title = new StringBuilder(), script = new StringBuilder();
        String ogTitle, ogDescription, description;
        final List<SocialNewsImageCandidate> images = new ArrayList<>();
        boolean inTitle, inJsonLd, inNonContent;
        int articleDepth;
        boolean articleCaptured;
        int primaryContentDepth;
        boolean primaryContentCaptured;
        @Override public void handleStartTag(HTML.Tag tag, MutableAttributeSet attrs, int pos) {
            if (tag == HTML.Tag.TITLE) inTitle = true;
            if ("article".equalsIgnoreCase(tag.toString()) && !articleCaptured) articleDepth++;
            if (!primaryContentCaptured && primaryContentDepth == 0 && isPrimaryContentContainer(attrs)) primaryContentDepth = 1;
            else if (primaryContentDepth > 0) primaryContentDepth++;
            if (tag == HTML.Tag.SCRIPT) { inNonContent = true; inJsonLd = "application/ld+json".equalsIgnoreCase(attr(attrs, "type")); if (inJsonLd) script.setLength(0); }
            if (tag == HTML.Tag.STYLE) inNonContent = true;
            if ("time".equalsIgnoreCase(tag.toString()) && "datepublished".equalsIgnoreCase(attr(attrs, "itemprop"))) add(attr(attrs, "datetime"), dates);
        }
        @Override public void handleSimpleTag(HTML.Tag tag, MutableAttributeSet attrs, int pos) {
            if (tag != HTML.Tag.META) return;
            String key = firstAttr(attrs, "property", "name", "itemprop"), value = attr(attrs, "content");
            if (key == null || value == null) return;
            switch (key.toLowerCase(Locale.ROOT)) {
                case "og:title", "twitter:title" -> ogTitle = value;
                case "og:description", "twitter:description" -> ogDescription = value;
                case "og:image", "og:image:url", "og:image:secure_url", "twitter:image", "twitter:image:src" -> addImage(images, value, null, null, null, "open-graph");
                case "description" -> description = value;
                case "article:published_time", "datepublished", "pubdate" -> add(value, dates);
            }
        }
        @Override public void handleEndTag(HTML.Tag tag, int pos) {
            if (tag == HTML.Tag.TITLE) inTitle = false;
            if (primaryContentDepth > 0 && --primaryContentDepth == 0) primaryContentCaptured = true;
            if ("article".equalsIgnoreCase(tag.toString()) && articleDepth > 0) {
                articleDepth--;
                if (articleDepth == 0) articleCaptured = true;
            }
            if (tag == HTML.Tag.SCRIPT) { if (inJsonLd && !script.isEmpty()) jsonLd.add(script.toString()); inJsonLd = false; inNonContent = false; }
            if (tag == HTML.Tag.STYLE) inNonContent = false;
        }
        @Override public void handleText(char[] data, int pos) {
            if (inTitle) append(title, data, 1000);
            if (inJsonLd) append(script, data, 200_000);
            else if (!inNonContent) {
                append(visible, data, 60_000);
                if (!articleCaptured && articleDepth > 0) append(articleVisible, data, 60_000);
                if (!primaryContentCaptured && primaryContentDepth > 0) append(primaryContent, data, 60_000);
            }
        }
        private static boolean isPrimaryContentContainer(MutableAttributeSet attrs) {
            String classes = attr(attrs, "class");
            String itemprop = attr(attrs, "itemprop");
            return (classes != null && classes.toLowerCase(Locale.ROOT).matches(".*(?:conteudo-noticia|field--name-body|article-body|article-content).*"))
                    || (itemprop != null && itemprop.equalsIgnoreCase("articleBody"));
        }
        private static void append(StringBuilder target, char[] value, int max) { if (target.length() < max) target.append(value, 0, Math.min(value.length, max - target.length())).append(' '); }
        private static String attr(MutableAttributeSet attrs, String name) {
            Object value = attrs.getAttribute(name);
            if (value == null) { var keys = attrs.getAttributeNames(); while (keys.hasMoreElements()) { Object key = keys.nextElement(); if (key.toString().equalsIgnoreCase(name)) { value = attrs.getAttribute(key); break; } } }
            return value == null ? null : value.toString();
        }
        private static String firstAttr(MutableAttributeSet attrs, String... names) { for (String name : names) { String value = attr(attrs, name); if (value != null && !value.isBlank()) return value; } return null; }
    }
}
