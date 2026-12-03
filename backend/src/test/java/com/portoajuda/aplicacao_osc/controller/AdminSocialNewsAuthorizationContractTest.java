package com.portoajuda.aplicacao_osc.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

class AdminSocialNewsAuthorizationContractTest {
    @Test void readRefreshAndModerationRoutesDeclareTheirDedicatedPermissions() throws Exception {
        assertPermission("status", "SOCIAL_NEWS_READ");
        assertPermission("publishers", "SOCIAL_NEWS_READ");
        assertPermission("runs", "SOCIAL_NEWS_READ", int.class);
        assertPermission("articles", "SOCIAL_NEWS_READ", String.class, String.class, int.class, int.class);
        assertPermission("referenceSources", "SOCIAL_NEWS_READ");
        assertPermission("createReference", "SOCIAL_NEWS_CURATE", com.portoajuda.aplicacao_osc.dto.request.AdminSocialNewsReferenceRequest.class);
        assertPermission("refresh", "SOCIAL_NEWS_REFRESH", com.portoajuda.aplicacao_osc.dto.request.AdminSocialNewsReasonRequest.class);
        assertPermission("hide", "SOCIAL_NEWS_MODERATE", long.class, com.portoajuda.aplicacao_osc.dto.request.AdminSocialNewsReasonRequest.class);
        assertPermission("block", "SOCIAL_NEWS_MODERATE", long.class, com.portoajuda.aplicacao_osc.dto.request.AdminSocialNewsReasonRequest.class);
        assertPermission("restore", "SOCIAL_NEWS_MODERATE", long.class, com.portoajuda.aplicacao_osc.dto.request.AdminSocialNewsReasonRequest.class);
    }

    private static void assertPermission(String methodName, String permission, Class<?>... parameters) throws Exception {
        Method method = AdminSocialNewsController.class.getMethod(methodName, parameters);
        PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);
        assertEquals(true, annotation != null && annotation.value().contains("AdminPermission)." + permission + ")"));
    }
}
