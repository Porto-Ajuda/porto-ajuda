package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import java.net.InetAddress;
import java.net.UnknownHostException;
import org.junit.jupiter.api.Test;

class SocialNewsSourcePolicyTest {
    @Test void acceptsOnlyHttpsAllowlistedPublisherUrlsAndCanonicalizesTracking() {
        var policy = new SocialNewsSourcePolicy();
        var canonical = policy.canonicalize("https://agenciabrasil.ebc.com.br/noticia/?utm_source=test&id=2#fragment");
        assertEquals("https://agenciabrasil.ebc.com.br/noticia/?id=2", canonical.toString());
        assertThrows(IllegalArgumentException.class, () -> policy.canonicalize("https://santos.sp.gov.br/noticia"));
        assertThrows(IllegalArgumentException.class, () -> policy.canonicalize("http://agenciabrasil.ebc.com.br/news"));
        assertThrows(IllegalArgumentException.class, () -> policy.canonicalize("https://evil.example/news"));
        assertThrows(IllegalArgumentException.class, () -> policy.canonicalize("https://user:pass@santos.sp.gov.br/news"));
        assertThrows(IllegalArgumentException.class, () -> policy.canonicalize("https://127.0.0.1/news"));
        assertThrows(IllegalArgumentException.class, () -> policy.canonicalize("https://agenciabrasil.ebc.com.br:8443/news"));
    }

    @Test void bloqueiaIpv4Ipv6EEnderecosDnsPrivados() throws Exception {
        var policy = new SocialNewsSourcePolicy();
        for (String ip : new String[] {"127.0.0.1", "10.2.3.4", "192.168.1.1", "169.254.169.254", "::1", "fc00::1"}) {
            InetAddress address = InetAddress.getByName(ip);
            assertTrue(SocialNewsSourcePolicy.isUnsafeAddress(address), ip);
        }
        assertThrows(UnknownHostException.class, () -> policy.resolvePublicAddresses("agenciabrasil.ebc.com.br",
                ignored -> new InetAddress[] {InetAddress.getByName("169.254.169.254")}));
        assertThrows(UnknownHostException.class, () -> policy.resolvePublicAddresses("localhost",
                ignored -> new InetAddress[] {InetAddress.getLoopbackAddress()}));
    }

    @Test void hostsAdicionaisPrecisamSerExatosEPermitemFontesDeOngVerificadas() {
        var policy = new SocialNewsSourcePolicy("www.ong-verificada.org.br,ong-verificada.org.br");
        assertTrue(policy.allowedHosts().contains("ong-verificada.org.br"));
        assertEquals("https://ong-verificada.org.br/noticia", policy.canonicalize("https://ong-verificada.org.br/noticia").toString());
        assertThrows(IllegalArgumentException.class, () -> new SocialNewsSourcePolicy("*.example.org"));
        assertThrows(IllegalArgumentException.class, () -> new SocialNewsSourcePolicy("10.0.0.1"));
    }

    @Test void referenceModeAllowsOnlyReviewedInstitutionalLinksAndNeverAddsThemToFetchAllowlist() {
        var policy = new SocialNewsSourcePolicy();
        var reference = policy.canonicalizeReferenceUrl("https://www.peruibe.sp.gov.br/2026/11/plano/");
        assertEquals("https://www.peruibe.sp.gov.br/2026/11/plano/", reference.toString());
        assertEquals("https://www.santos.sp.gov.br/?q=noticia%2Frosas-laranjas",
                policy.canonicalizeReferenceUrl("https://www.santos.sp.gov.br/?q=noticia%2Frosas-laranjas").toString());
        assertEquals("https://www.santos.sp.gov.br/?q=node%2F175426",
                policy.canonicalizeReferenceUrl("https://www.santos.sp.gov.br/?q=node%2F175426").toString());
        assertEquals(SocialNewsSourcePolicy.PublicationMode.REFERENCE_ONLY,
                policy.publicationMode(reference.getHost()));
        assertEquals(SocialNewsSourcePolicy.SourceClass.OFFICIAL_INSTITUTIONAL,
                policy.sourceClass(reference.getHost()));
        assertEquals("https://www.peruibe.sp.gov.br/images/approved.jpg",
                policy.canonicalizeReferenceImage("www.peruibe.sp.gov.br", "https://www.peruibe.sp.gov.br/images/approved.jpg").toString());
        assertThrows(IllegalArgumentException.class, () -> policy.canonicalizeReferenceImage(
                "www.peruibe.sp.gov.br", "https://cdn.example.com/image.jpg"));
        assertThrows(IllegalArgumentException.class, () -> policy.canonicalize("https://www.peruibe.sp.gov.br/story"));
        assertEquals(SocialNewsSourcePolicy.SourceClass.PROHIBITED, policy.sourceClass("news.example.com"));
        for (String url : new String[] {
                "http://www.peruibe.sp.gov.br/story",
                "https://user:password@www.peruibe.sp.gov.br/story",
                "https://www.peruibe.sp.gov.br/story?redirect=https://evil.example",
                "https://www.peruibe.sp.gov.br/story#section",
                "https://news.example.com/story"}) {
            assertThrows(IllegalArgumentException.class, () -> policy.canonicalizeReferenceUrl(url));
        }
    }

    @Test void authorizesOnlyFirstPartyAgencyBrasilPhotographsWithIdentifiableCreditAndNoncommercialConfirmation() {
        var policy = new SocialNewsSourcePolicy();
        var ownPhoto = new SocialNewsImageCandidate("https://agenciabrasil.ebc.com.br/image.jpg",
                "Ana Silva/Agência Brasil", "Ana Silva/Agência Brasil", "Atendimento comunitário");
        var allowed = policy.authorizeArticleImage("agenciabrasil.ebc.com.br", ownPhoto, true);
        assertTrue(allowed.authorized());
        assertTrue(allowed.evidence().contains("não comercial"));
        assertFalse(policy.authorizeArticleImage("agenciabrasil.ebc.com.br", ownPhoto, false).authorized());
        assertFalse(policy.authorizeArticleImage("agenciabrasil.ebc.com.br",
                new SocialNewsImageCandidate("https://agenciabrasil.ebc.com.br/image.jpg", null, null, null), true).authorized());
        assertFalse(policy.authorizeArticleImage("agenciabrasil.ebc.com.br",
                new SocialNewsImageCandidate("https://agenciabrasil.ebc.com.br/image.jpg", "Reuters/Agência Brasil",
                        "Reuters/Agência Brasil — direitos reservados", null), true).authorized());
        assertFalse(policy.authorizeArticleImage("agenciabrasil.ebc.com.br",
                new SocialNewsImageCandidate("https://images.example.org/image.jpg", "Ana/Agência Brasil", "Agência Brasil", null), true).authorized());
    }

    @Test void permitsOnlyTheAgencyImageProxyWhenTheFigureEmbedsItsOwnOriginalDrupalAsset() {
        var policy = new SocialNewsSourcePolicy();
        String proxy = "https://imagens.ebc.com.br/hash/1170x700/smart/https://agenciabrasil.ebc.com.br/sites/default/files/photo.jpg.jpeg?itok=abc";
        var ownFigure = new SocialNewsImageCandidate(proxy, "Paulo Pinto/Agência Brasil",
                "© Paulo Pinto/Agência Brasil", "Legenda editorial", "article-figure");
        assertEquals(proxy, policy.authorizeArticleImage("agenciabrasil.ebc.com.br", ownFigure, true).imageUrl());
        var openGraphOnly = new SocialNewsImageCandidate(proxy, "Paulo Pinto/Agência Brasil",
                "© Paulo Pinto/Agência Brasil", "Legenda editorial", "open-graph");
        assertFalse(policy.authorizeArticleImage("agenciabrasil.ebc.com.br", openGraphOnly, true).authorized());
        var rssCredit = new SocialNewsImageCandidate(proxy, "Paulo Pinto/Agência Brasil",
                "© Paulo Pinto/Agência Brasil", "Legenda editorial", "rss-media");
        assertTrue(policy.authorizeArticleImage("agenciabrasil.ebc.com.br", rssCredit, true).authorized());
        var proxyToAnotherHost = new SocialNewsImageCandidate(
                "https://imagens.ebc.com.br/hash/https://images.example.org/photo.jpg", "Paulo Pinto/Agência Brasil",
                "© Paulo Pinto/Agência Brasil", null, "article-figure");
        assertFalse(policy.authorizeArticleImage("agenciabrasil.ebc.com.br", proxyToAnotherHost, true).authorized());
        assertThrows(IllegalArgumentException.class, () -> policy.canonicalize("https://imagens.ebc.com.br/news"));
        assertThrows(UnknownHostException.class, () -> policy.resolvePublicImageAddresses("imagens.ebc.com.br",
                ignored -> new InetAddress[] {InetAddress.getLoopbackAddress()}));
        assertThrows(UnknownHostException.class, () -> policy.resolvePublicImageAddresses("images.example.org",
                ignored -> new InetAddress[] {InetAddress.getByName("8.8.8.8")}));
    }

    @Test void thirdPartyImageNeedsAnExactManuallyVerifiedOfficialLicenseGrant() {
        String image = "https://imagens.ebc.com.br/hash/1170x700/smart/https://agenciabrasil.ebc.com.br/sites/default/files/photo.jpg.jpeg?itok=abc";
        String credit = "© Prefeitura/Poços de Caldas";
        String grant = "agenciabrasil.ebc.com.br|" + image + "|-|" + credit
                + "|https://pocosdecaldas.mg.gov.br/licencas/fotografia|EXPLICIT_NONCOMMERCIAL";
        var policy = new SocialNewsSourcePolicy("", grant);
        var exactPhoto = new SocialNewsImageCandidate(image, null, credit, "Legenda original", "article-figure");

        var result = policy.authorizeArticleImage("agenciabrasil.ebc.com.br", exactPhoto, true);

        assertTrue(result.authorized());
        assertTrue(result.evidence().contains("pocosdecaldas.mg.gov.br/licencas/fotografia"));
        assertFalse(policy.authorizeArticleImage("agenciabrasil.ebc.com.br", exactPhoto, false).authorized());
        assertEquals("THIRD_PARTY_CREDIT_NOT_AUTHORIZED", policy.authorizeArticleImage(
                "agenciabrasil.ebc.com.br", new SocialNewsImageCandidate(image, null,
                        "© Outra Prefeitura", "Legenda original", "article-figure"), true).evidence());
    }

    @Test void rejectsImageRightsEvidenceUrlsOutsideExactOfficialHttpsHosts() {
        String image = "https://imagens.ebc.com.br/hash/1170x700/smart/https://agenciabrasil.ebc.com.br/sites/default/files/photo.jpg.jpeg?itok=abc";
        String grant = "agenciabrasil.ebc.com.br|" + image + "|-|© Prefeitura/Poços de Caldas"
                + "|https://pocosdecaldas.mg.gov.br.evil.example/license|EXPLICIT_NONCOMMERCIAL";
        assertThrows(IllegalArgumentException.class, () -> new SocialNewsSourcePolicy("", grant));
    }
}
