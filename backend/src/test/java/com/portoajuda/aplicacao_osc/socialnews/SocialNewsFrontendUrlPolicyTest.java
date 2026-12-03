package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class SocialNewsFrontendUrlPolicyTest {
    @Test
    void acceptsHttpLoopbackOnlyInExplicitDevelopmentEnvironment() {
        var development = new MockEnvironment().withProperty("app.environment", "development");

        assertEquals("http://localhost:8080", SocialNewsFrontendUrlPolicy.validate("http://localhost:8080/", development));
        assertEquals("http://127.0.0.1:8080", SocialNewsFrontendUrlPolicy.validate("http://127.0.0.1:8080", development));
        assertEquals("http://[::1]:8080", SocialNewsFrontendUrlPolicy.validate("http://[::1]:8080", development));
    }

    @Test
    void productionAndDeploymentMarkersRequireHttpsEvenWhenAppEnvSaysDevelopment() {
        var production = new MockEnvironment().withProperty("app.environment", "production");
        var railway = new MockEnvironment().withProperty("app.environment", "development")
                .withProperty("RAILWAY_ENVIRONMENT", "production");

        assertEquals("https://portoajuda.example", SocialNewsFrontendUrlPolicy.validate("https://portoajuda.example", production));
        assertThrows(IllegalArgumentException.class,
                () -> SocialNewsFrontendUrlPolicy.validate("http://localhost:8080", production));
        assertThrows(IllegalArgumentException.class,
                () -> SocialNewsFrontendUrlPolicy.validate("http://127.0.0.1", railway));
    }

    @Test
    void rejectsMalformedUnsafeCredentialBearingAndDeceptiveUrls() {
        var development = new MockEnvironment().withProperty("app.environment", "development");
        for (String invalid : new String[] {
                "not a URL", "//portoajuda.example", "javascript:alert(1)", "file:///tmp/site",
                "http://example.com", "http://localhost.evil.example", "https://localhost.evil.example",
                "https://user:password@portoajuda.example", "https://portoajuda.example/?next=x",
                "https://portoajuda.example/#fragment", "https://portoajuda.example:70000"
        }) {
            assertThrows(IllegalArgumentException.class,
                    () -> SocialNewsFrontendUrlPolicy.validate(invalid, development), invalid);
        }
    }

    @Test
    void invalidRssUrlDoesNotBlockStartupWhenNewsFeatureIsDisabled() {
        var production = new MockEnvironment().withProperty("app.environment", "production");

        assertEquals(SocialNewsFrontendUrlPolicy.DEFAULT_PUBLIC_FRONTEND_URL,
                SocialNewsFrontendUrlPolicy.resolve("http://localhost:8080", false, production));
        assertThrows(IllegalArgumentException.class,
                () -> SocialNewsFrontendUrlPolicy.resolve("http://localhost:8080", true, production));
    }
}
