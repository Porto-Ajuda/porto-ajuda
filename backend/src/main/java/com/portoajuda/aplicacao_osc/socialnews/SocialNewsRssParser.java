package com.portoajuda.aplicacao_osc.socialnews;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.text.MutableAttributeSet;
import javax.swing.text.html.HTML;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.parser.ParserDelegator;
import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import org.springframework.stereotype.Component;

/** RSS 2.0 and Atom reader. It uses only publisher-declared pubDate/published values. */
@Component
public class SocialNewsRssParser {
    private static final int MAX_ENTRIES_PER_FEED = 300;
    private static final int MAX_FIELD_CHARS = 5000;
    private static final int MAX_EXCERPT_CHARS = 600;

    private final SocialNewsSourcePolicy sourcePolicy;

    public SocialNewsRssParser(SocialNewsSourcePolicy sourcePolicy) { this.sourcePolicy = sourcePolicy; }

    public ParseResult parse(SafeSocialNewsFeedFetcher.FetchedFeed feed, Instant now, int maxItems) {
        XMLStreamReader reader = null;
        List<SocialNewsFeedItem> items = new ArrayList<>();
        int missingDates = 0;
        int invalidItems = 0;
        int expired = 0;
        int future = 0;
        String feedHost = java.net.URI.create(feed.canonicalUrl()).getHost();
        String expectedSource = sourcePolicy.sourceName(feedHost);
        try {
            XMLInputFactory factory = XMLInputFactory.newFactory();
            setFactoryProperty(factory, XMLInputFactory.SUPPORT_DTD, false);
            setFactoryProperty(factory, "javax.xml.stream.isSupportingExternalEntities", false);
            setFactoryProperty(factory, XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setXMLResolver((publicId, systemId, baseUri, namespace) -> {
                throw new XMLStreamException("External XML resources are disabled.");
            });
            reader = factory.createXMLStreamReader(new ByteArrayInputStream(feed.content()));
            Entry current = null;
            String capture = null;
            StringBuilder text = new StringBuilder();
            int entryCount = 0;
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.START_ELEMENT) {
                    String local = reader.getLocalName().toLowerCase(java.util.Locale.ROOT);
                    if ("item".equals(local) || "entry".equals(local)) {
                        if (current != null) throw new FeedParseFailure("INVALID_FEED_SHAPE");
                        current = new Entry();
                        current.format = local;
                        capture = null;
                        if (++entryCount > MAX_ENTRIES_PER_FEED) throw new FeedParseFailure("FEED_ENTRY_LIMIT");
                    } else if (current != null) {
                        String namespace = reader.getNamespaceURI();
                        if (("content".equals(local) || "thumbnail".equals(local))
                                && (namespace == null || namespace.contains("search.yahoo.com/mrss"))) {
                            String imageUrl = reader.getAttributeValue(null, "url");
                            String medium = reader.getAttributeValue(null, "medium");
                            String type = reader.getAttributeValue(null, "type");
                            if (imageUrl != null && ("image".equalsIgnoreCase(medium)
                                    || type == null || type.toLowerCase(java.util.Locale.ROOT).startsWith("image/"))) {
                                current.mediaImageUrls.add(bounded(imageUrl, 2048));
                            }
                        }
                        if ("link".equals(local) && "entry".equals(current.format)) {
                            String rel = reader.getAttributeValue(null, "rel");
                            String href = reader.getAttributeValue(null, "href");
                            if ((rel == null || "alternate".equalsIgnoreCase(rel)) && href != null) current.link = bounded(href, 2048);
                        } else if (namespace != null && namespace.contains("search.yahoo.com/mrss")
                                && Set.of("credit", "title", "description").contains(local)) {
                            capture = "media-" + local;
                            text.setLength(0);
                        } else if (Set.of("title", "link", "description", "summary", "pubdate", "published", "creator", "author").contains(local)) {
                            if ("link".equals(local) && current.link != null) continue;
                            if ("updated".equals(local)) continue;
                            capture = local;
                            text.setLength(0);
                        }
                    }
                } else if (event == XMLStreamConstants.CHARACTERS || event == XMLStreamConstants.CDATA) {
                    if (current != null && capture != null && text.length() < MAX_FIELD_CHARS) {
                        text.append(reader.getText(), 0, Math.min(reader.getTextLength(), MAX_FIELD_CHARS - text.length()));
                    }
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    String local = reader.getLocalName().toLowerCase(java.util.Locale.ROOT);
                    if (current != null && capture != null && (local.equals(capture)
                            || capture.startsWith("media-") && local.equals(capture.substring("media-".length())))) {
                        String value = text.toString().trim();
                        switch (capture) {
                            case "title" -> current.title = bounded(value, 500);
                            case "link" -> current.link = bounded(value, 2048);
                            case "description", "summary" -> {
                                if (current.excerpt.isBlank()) current.excerpt = extractText(value);
                            }
                            case "creator", "author" -> current.author = bounded(value, 200);
                            case "media-credit" -> current.mediaCredit = bounded(value, 300);
                            case "media-title", "media-description" -> current.mediaCaption = bounded(value, 800);
                            case "pubdate", "published" -> current.publicationDate = bounded(value, 100);
                            default -> { }
                        }
                        capture = null;
                    }
                    if ("item".equals(local) || "entry".equals(local)) {
                        if (current != null) {
                            SocialNewsFeedItem parsed = item(current, expectedSource, now);
                            if (parsed == null) {
                                Instant date = SocialNewsArticleValidator.parseDate(current.publicationDate);
                                if (current.publicationDate == null || date == null) missingDates++;
                                else if (date.isAfter(now)) future++;
                                else if (date.isBefore(now.minus(Duration.ofDays(7)))) expired++;
                                else invalidItems++;
                            } else if (items.size() < maxItems) items.add(parsed);
                        }
                        current = null;
                        capture = null;
                    }
                }
            }
        } catch (FeedParseFailure failure) {
            throw failure;
        } catch (Exception malformed) {
            throw new FeedParseFailure("INVALID_FEED_XML");
        } finally {
            if (reader != null) try { reader.close(); } catch (XMLStreamException ignored) { }
        }
        return new ParseResult(items, missingDates, future, expired, invalidItems);
    }

    private SocialNewsFeedItem item(Entry entry, String expectedSource, Instant now) {
        if (entry.title == null || entry.title.isBlank() || entry.link == null || entry.publicationDate == null) return null;
        Instant publishedAt = SocialNewsArticleValidator.parseDate(entry.publicationDate);
        if (publishedAt == null || publishedAt.isAfter(now) || publishedAt.isBefore(now.minus(Duration.ofDays(7)))) return null;
        final String canonical;
        try { canonical = sourcePolicy.canonicalize(entry.link).toString(); }
        catch (IllegalArgumentException invalidUrl) { return null; }
        String actualSource = sourcePolicy.sourceName(java.net.URI.create(canonical).getHost());
        if (!actualSource.equals(expectedSource)) return null;
        String excerpt = extractText(entry.excerpt);
        if (excerpt.length() > MAX_EXCERPT_CHARS) excerpt = excerpt.substring(0, MAX_EXCERPT_CHARS);
        List<SocialNewsImageCandidate> images = entry.mediaImageUrls.stream().distinct().limit(10)
                .map(url -> new SocialNewsImageCandidate(url, entry.mediaCredit, entry.mediaCredit, entry.mediaCaption, "rss-media" )).toList();
        return new SocialNewsFeedItem(canonical, actualSource, bounded(entry.title, 500), excerpt, publishedAt, entry.author, images);
    }

    private static String extractText(String html) {
        if (html == null || html.isBlank()) return "";
        StringBuilder text = new StringBuilder();
        try {
            new ParserDelegator().parse(new StringReader(html), new HTMLEditorKit.ParserCallback() {
                @Override public void handleText(char[] data, int position) {
                    if (text.length() < MAX_FIELD_CHARS) text.append(data).append(' ');
                }
            }, true);
        } catch (IOException ignored) {
            // Treat an unparseable description as no geographic evidence.
        }
        return text.toString().replaceAll("\\s+", " ").trim();
    }

    private static String bounded(String value, int maximum) {
        if (value == null) return "";
        String clean = value.replaceAll("[\\p{Cc}&&[^\\n\\t]]", " ").replaceAll("\\s+", " ").trim();
        return clean.length() > maximum ? clean.substring(0, maximum) : clean;
    }

    private static void setFactoryProperty(XMLInputFactory factory, String name, Object value) {
        try { factory.setProperty(name, value); }
        catch (IllegalArgumentException unsupported) {
            if (XMLInputFactory.SUPPORT_DTD.equals(name)
                    || "javax.xml.stream.isSupportingExternalEntities".equals(name)) throw unsupported;
        }
    }

    public record ParseResult(List<SocialNewsFeedItem> items, int missingDates, int futureDates,
            int expiredDates, int invalidItems) {
        public ParseResult { items = List.copyOf(items); }
    }

    public static final class FeedParseFailure extends RuntimeException {
        private final String code;
        public FeedParseFailure(String code) { super(code); this.code = code; }
        public String code() { return code; }
    }

    private static final class Entry {
        String title = "";
        String link;
        String excerpt = "";
        String publicationDate = "";
        String format = "";
        String author = "";
        final List<String> mediaImageUrls = new ArrayList<>();
        String mediaCredit;
        String mediaCaption;
    }
}
