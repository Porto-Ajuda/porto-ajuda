package com.portoajuda.aplicacao_osc.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.portoajuda.aplicacao_osc.socialnews.SocialNewsPublicPage;
import com.portoajuda.aplicacao_osc.socialnews.SocialNewsRefreshService;
import com.portoajuda.aplicacao_osc.socialnews.SocialNewsRssWriter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

class SocialNewsControllerPaginationTest {
    @Test void publicListReturnsPaginatedContractAndRejectsInvalidSizes() throws Exception {
        var service = mock(SocialNewsRefreshService.class);
        var rss = mock(SocialNewsRssWriter.class);
        var controller = new SocialNewsController(service, rss, Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC));
        var snapshot = Instant.parse("2026-11-30T12:00:00Z");
        when(service.publicPage(0, 10, null)).thenReturn(new SocialNewsPublicPage(List.of(), 0, 10, 0, 0, false, false, snapshot));
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();

        var response = mvc.perform(get("/noticias-sociais"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn().getResponse();
        assertTrue(response.getContentAsString().contains("\"totalElements\":0"));
        assertTrue(response.getContentAsString().contains("\"snapshotAt\":"));
        verify(service).publicPage(0, 10, null);

        when(service.publicPage(-1, 10, null)).thenThrow(new IllegalArgumentException("PAGINATION_INVALID"));
        assertEquals(HttpStatus.BAD_REQUEST.value(), mvc.perform(get("/noticias-sociais?page=-1"))
                .andReturn().getResponse().getStatus());
        verify(service).publicPage(-1, 10, null);

        when(service.publicPage(0, 11, null)).thenThrow(new IllegalArgumentException("PAGINATION_INVALID"));
        assertEquals(HttpStatus.BAD_REQUEST.value(), mvc.perform(get("/noticias-sociais?size=11"))
                .andReturn().getResponse().getStatus());
        assertEquals(HttpStatus.BAD_REQUEST.value(), mvc.perform(get("/noticias-sociais?page=malformed"))
                .andReturn().getResponse().getStatus());
    }
}
