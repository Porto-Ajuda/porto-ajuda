package com.portoajuda.aplicacao_osc.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.portoajuda.aplicacao_osc.service.DoacaoService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class DoacaoStripeWebhookControllerTest {
    private static final String TEST_SIGNING_SECRET = "webhook-test-secret-only";
    private static final String BODY = """
            {"id":"evt_local_fixture","object":"event","type":"customer.created",
             "account":"acct_fixture","livemode":false,"data":{"object":{}}}
            """;

    @Test
    void refusesMissingWebhookConfigurationOrSignature() {
        DoacaoService service = mock(DoacaoService.class);
        var unconfigured = new DoacaoStripeWebhookController(service, " ");
        var unavailable = assertThrows(ResponseStatusException.class,
                () -> unconfigured.receive(BODY, "signature"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, unavailable.getStatusCode());

        var configured = new DoacaoStripeWebhookController(service, TEST_SIGNING_SECRET);
        var missing = assertThrows(ResponseStatusException.class,
                () -> configured.receive(BODY, null));
        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatusCode());
        verifyNoInteractions(service);
    }

    @Test
    void verifiesTheStripeSignatureBeforeDispatchingAnEvent() throws Exception {
        DoacaoService service = mock(DoacaoService.class);
        var controller = new DoacaoStripeWebhookController(service, TEST_SIGNING_SECRET);

        var response = controller.receive(BODY, signatureFor(BODY, TEST_SIGNING_SECRET));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(service).processarEvento(eq("evt_local_fixture"), eq("customer.created"),
                eq("acct_fixture"), eq(false), any());
    }

    @Test
    void rejectsAnInvalidStripeSignatureWithoutDispatching() {
        DoacaoService service = mock(DoacaoService.class);
        var controller = new DoacaoStripeWebhookController(service, TEST_SIGNING_SECRET);

        var rejected = assertThrows(ResponseStatusException.class,
                () -> controller.receive(BODY, "t=" + Instant.now().getEpochSecond() + ",v1=00"));

        assertEquals(HttpStatus.BAD_REQUEST, rejected.getStatusCode());
        verifyNoInteractions(service);
    }

    private static String signatureFor(String body, String secret) throws Exception {
        long timestamp = Instant.now().getEpochSecond();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
        return "t=" + timestamp + ",v1=" + HexFormat.of().formatHex(digest);
    }
}
