package com.portoajuda.aplicacao_osc.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Editorially supplied facts only; the server never fetches sourceUrl or imageUrl. */
public record AdminSocialNewsReferenceRequest(
        @NotBlank @Size(max = 2048) String sourceUrl,
        @NotBlank @Size(max = 255) String sourceHost,
        @NotBlank @Size(max = 500) String headline,
        @Size(max = 300) String summary,
        @NotNull LocalDate publicationDate,
        @Size(max = 40) String municipality,
        @Size(max = 16) String geographicScope,
        @Size(max = 2) String stateCode,
        @NotBlank @Size(max = 40) String causeId,
        @NotBlank @Size(min = 12, max = 500) String geographicEvidence,
        @NotBlank @Size(min = 20, max = 800) String editorialReason,
        @Size(max = 2048) String imageUrl,
        boolean originalPublicationReviewed,
        boolean sourceTermsPermitReference,
        boolean dateAndMunicipalityVerified,
        boolean independentEditorialText,
        boolean nonCommercialSocialInitiative,
        boolean communityParticipationOpportunity,
        boolean imageReuseAuthorized) {

    public AdminSocialNewsReferenceRequest(String sourceUrl, String sourceHost, String headline, String summary,
            LocalDate publicationDate, String municipality, String causeId, String geographicEvidence,
            String editorialReason, String imageUrl, boolean originalPublicationReviewed,
            boolean sourceTermsPermitReference, boolean dateAndMunicipalityVerified,
            boolean independentEditorialText, boolean nonCommercialSocialInitiative,
            boolean communityParticipationOpportunity, boolean imageReuseAuthorized) {
        this(sourceUrl, sourceHost, headline, summary, publicationDate, municipality,
                municipality == null || municipality.isBlank() ? "NATIONAL" : "REGIONAL",
                municipality == null || municipality.isBlank() ? null : "SP", causeId, geographicEvidence,
                editorialReason, imageUrl, originalPublicationReviewed, sourceTermsPermitReference,
                dateAndMunicipalityVerified, independentEditorialText, nonCommercialSocialInitiative,
                communityParticipationOpportunity, imageReuseAuthorized);
    }

    @AssertTrue(message = "Confirme a revisÃ£o da publicaÃ§Ã£o original.")
    public boolean isOriginalPublicationReviewed() { return originalPublicationReviewed; }

    @AssertTrue(message = "Confirme que os termos da fonte permitem inserir a referÃªncia manual.")
    public boolean isSourceTermsPermitReference() { return sourceTermsPermitReference; }

    @AssertTrue(message = "Confirme a data e a relevÃ¢ncia geogrÃ¡fica da publicaÃ§Ã£o.")
    public boolean isDateAndMunicipalityVerified() { return dateAndMunicipalityVerified; }

    @AssertTrue(message = "Use tÃ­tulo e descriÃ§Ã£o editoriais independentes.")
    public boolean isIndependentEditorialText() { return independentEditorialText; }

    @AssertTrue(message = "Confirme que a referÃªncia trata de iniciativa social e nÃ£o Ã© publicidade.")
    public boolean isNonCommercialSocialInitiative() { return nonCommercialSocialInitiative; }
}
