
package com.portoajuda.aplicacao_osc.segurity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
public class CorsConfig {

        @Value("${ALLOWED_ORIGINS}")
        private String allowedOrigins;

        @Bean
        public CorsConfigurationSource corsConfigurationSource() {
                CorsConfiguration config = new CorsConfiguration();

                config.setAllowedOrigins(
                                Arrays.stream(allowedOrigins.split(","))
                                                .map(String::trim)
                                                .filter(origin -> !origin.isEmpty())
                                                .toList());

                config.setAllowedMethods(List.of(
                                "GET", "POST", "PUT", "PATCH",
                                "DELETE", "OPTIONS"));

                config.setAllowedHeaders(List.of(
                                "Accept",
                                "Content-Type",
                                "Authorization",
                                "X-XSRF-TOKEN",
                                "X-CSRF-TOKEN"));

                config.setExposedHeaders(List.of(
                                "X-PA-ADMIN-SERVER-TIME",
                                "X-PA-ADMIN-ABSOLUTE-EXPIRES-AT",
                                "X-PA-ADMIN-IDLE-EXPIRES-AT"));

                config.setAllowCredentials(true);
                config.setMaxAge(3600L);

                UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();

                source.registerCorsConfiguration("/**", config);

                return source;
        }
}
