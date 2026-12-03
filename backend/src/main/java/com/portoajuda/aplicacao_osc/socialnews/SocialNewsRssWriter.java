package com.portoajuda.aplicacao_osc.socialnews;

import java.io.StringWriter;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class SocialNewsRssWriter {
    private static final DateTimeFormatter RSS_DATE = DateTimeFormatter.RFC_1123_DATE_TIME.withZone(ZoneOffset.UTC);
    private final String frontendUrl;

    public SocialNewsRssWriter(@Value("${app.frontend-url:https://www.portoajuda.com.br}") String frontendUrl,
            @Value("${app.social-news.enabled:false}") boolean socialNewsEnabled, Environment environment) {
        this.frontendUrl = SocialNewsFrontendUrlPolicy.resolve(frontendUrl, socialNewsEnabled, environment);
    }

    public String write(List<SocialNewsArticle> articles, Instant builtAt) {
        StringWriter output = new StringWriter();
        try {
            XMLStreamWriter xml = XMLOutputFactory.newFactory().createXMLStreamWriter(output);
            xml.writeStartDocument("UTF-8", "1.0");
            xml.writeStartElement("rss");
            xml.writeAttribute("version", "2.0");
            xml.writeStartElement("channel");
            element(xml, "title", "Porto Ajuda — Notícias e campanhas sociais");
            element(xml, "link", frontendUrl + "/iniciativas");
            element(xml, "description", "Notícias sociais recentes do Brasil, com prioridade para a Baixada Santista, curadoria automática ou editorial e links para as publicações originais.");
            element(xml, "language", "pt-BR");
            element(xml, "lastBuildDate", RSS_DATE.format(builtAt));
            for (SocialNewsArticle article : articles) writeItem(xml, article);
            xml.writeEndElement();
            xml.writeEndElement();
            xml.writeEndDocument();
            xml.close();
            return output.toString();
        } catch (XMLStreamException invalidXml) {
            throw new IllegalStateException("Não foi possível gerar o RSS.");
        }
    }

    private static void writeItem(XMLStreamWriter xml, SocialNewsArticle article) throws XMLStreamException {
        xml.writeStartElement("item");
        element(xml, "title", article.headline());
        element(xml, "description", article.summary());
        element(xml, "link", article.canonicalUrl());
        xml.writeStartElement("guid");
        xml.writeAttribute("isPermaLink", "true");
        xml.writeCharacters(article.canonicalUrl());
        xml.writeEndElement();
        element(xml, "pubDate", RSS_DATE.format(article.publishedAt()));
        if (article.isReferenceOnly()) {
            xml.writeStartElement("category");
            xml.writeAttribute("domain", "publication-mode");
            xml.writeCharacters("reference-only");
            xml.writeEndElement();
        }
        xml.writeStartElement("source");
        xml.writeAttribute("url", article.canonicalUrl());
        xml.writeCharacters(article.sourceName());
        xml.writeEndElement();
        if (article.municipality() != null) {
            xml.writeStartElement("category");
            xml.writeAttribute("domain", "municipality");
            xml.writeCharacters(article.municipality());
            xml.writeEndElement();
        }
        xml.writeStartElement("category");
        xml.writeAttribute("domain", "geographic-scope");
        xml.writeCharacters(article.geographicScope() == null ? "REGIONAL" : article.geographicScope());
        xml.writeEndElement();
        if (article.stateCode() != null) {
            xml.writeStartElement("category");
            xml.writeAttribute("domain", "state-code");
            xml.writeCharacters(article.stateCode());
            xml.writeEndElement();
        }
        xml.writeStartElement("category");
        xml.writeAttribute("domain", "social-cause");
        xml.writeCharacters(article.causeId());
        xml.writeEndElement();
        xml.writeEndElement();
    }

    private static void element(XMLStreamWriter xml, String name, String value) throws XMLStreamException {
        xml.writeStartElement(name);
        xml.writeCharacters(value == null ? "" : value);
        xml.writeEndElement();
    }
}
