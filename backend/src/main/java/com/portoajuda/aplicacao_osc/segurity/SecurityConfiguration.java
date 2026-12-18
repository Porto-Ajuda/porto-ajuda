package com.portoajuda.aplicacao_osc.segurity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.web.cors.CorsConfigurationSource;

import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfiguration {

        private final JwtAuthFilter jwtAuthFilter;
        private final AdminSessionAuthFilter adminSessionAuthFilter;

        @Bean
        public FilterRegistrationBean<JwtAuthFilter> jwtAuthFilterServletRegistration() {
                FilterRegistrationBean<JwtAuthFilter> registration = new FilterRegistrationBean<>(jwtAuthFilter);
                registration.setEnabled(false);
                return registration;
        }

        @Bean
        public FilterRegistrationBean<AdminSessionAuthFilter> adminSessionAuthFilterServletRegistration() {
                FilterRegistrationBean<AdminSessionAuthFilter> registration =
                                new FilterRegistrationBean<>(adminSessionAuthFilter);
                registration.setEnabled(false);
                return registration;
        }

        @Bean
        public SecurityFilterChain filterChain(
                        HttpSecurity http,
                        CorsConfigurationSource corsConfigurationSource,
                        @Value("${app.cookies.secure:true}") boolean secureCookies)
                        throws Exception {

                CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
                // The SPA is cross-origin. Keep the synchronizer cookie available to credentialed
                // requests; the matching header remains mandatory for every state-changing request.
                csrfRepository.setCookieCustomizer(cookie -> cookie
                                .secure(secureCookies)
                                .sameSite(secureCookies ? "None" : "Lax"));

                http
                                .csrf(csrf -> csrf
                                                .csrfTokenRepository(csrfRepository)
                                                .csrfTokenRequestHandler(
                                                                new CsrfTokenRequestAttributeHandler())
                                                .ignoringRequestMatchers("/stripe/campaign-webhook", "/stripe/donation-webhook"))

                                .cors(cors -> cors.configurationSource(corsConfigurationSource))

                                .headers(headers -> headers
                                                .frameOptions(frame -> frame.sameOrigin()))

                                .sessionManagement(session -> session
                                                .sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                                .exceptionHandling(ex -> ex
                                                .authenticationEntryPoint(
                                                                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))

                                .authorizeHttpRequests(auth -> auth

                                                // Arquivos e páginas públicas
                                                .requestMatchers(
                                                                "/",
                                                                "/apoie",
                                                                "/contato",
                                                                "/login",
                                                                "/catalogo",
                                                                "/sobre",
                                                                "/iniciativas",
                                                                "/contribuicao",
                                                                "/doacao-ong",
                                                                "/oscs",
                                                                "/proximidade",
                                                                "/apoio",
                                                                "/ong-profile",
                                                                "/stripe/success",
                                                                "/stripe/cancel",
                                                                "/stripe/campaign-webhook",
                                                                "/stripe/donation-webhook",
                                                                "/cadastro-osc",
                                                                "/pages/**",
                                                                "/assets/**",
                                                                "/styles/**",
                                                                "/components/**",
                                                                "/doom/**")
                                                .permitAll()

                                                // A página é pública; os dados pessoais seguem protegidos em /usuario/perfil.
                                                .requestMatchers(HttpMethod.GET, "/perfil")
                                                .permitAll()

                                                // Configuração pública mínima usada pelo frontend estático.
                                                // Mantenha a permissão restrita ao GET deste único arquivo.
                                                .requestMatchers(HttpMethod.GET, "/runtime-config.js")
                                                .permitAll()

                                                // Rotas públicas de autenticação
                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/usuario/csrf")
                                                .permitAll()

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/usuario/confirmar-email")
                                                .permitAll()

                                                .requestMatchers(
                                                                HttpMethod.POST,
                                                                "/usuario/register",
                                                                "/usuario/login",
                                                                "/usuario/confirmar-email",
                                                                "/usuario/trocar-codigo",
                                                                "/usuario/reenviar-confirmacao",
                                                                "/usuario/recuperacao-senha/solicitar",
                                                                "/usuario/recuperacao-senha/redefinir",
                                                                "/usuario/cancelar-exclusao",
                                                                "/usuario/refresh")
                                                .permitAll()

                                                // A autenticação admin inicia sem sessão comum; a verificação
                                                // de credenciais e códigos é feita no serviço do backend.
                                                .requestMatchers(HttpMethod.POST, "/admin/auth/**")
                                                .permitAll()

                                                .requestMatchers(HttpMethod.GET, "/admin/auth/sandbox/challenges/*/code")
                                                .permitAll()

                                                // Documentação
                                                .requestMatchers(
                                                                "/swagger-ui.html",
                                                                "/swagger-ui/**",
                                                                "/v3/api-docs/**",
                                                                "/v3/api-docs",
                                                                "/swagger-resources/**",
                                                                "/webjars/**")
                                                .permitAll()

                                                // Outras rotas públicas
                                                .requestMatchers(
                                                                "/error",
                                                                "/api/config/**",
                                                                "/osc/list",
                                                                "/osc/verificacao/config")
                                                .permitAll()

                                                .requestMatchers(HttpMethod.GET,
                                                                "/noticias-sociais",
                                                                "/noticias-sociais/rss.xml",
                                                                "/support-assistant/intro",
                                                                "/support-assistant/public-search",
                                                                "/donation-campaigns",
                                                                "/donation-campaigns/*",
                                                                "/donation-campaigns/*/payment-availability")
                                                .permitAll()

                                                // Preflight CORS
                                                .requestMatchers(
                                                                HttpMethod.OPTIONS, "/**")
                                                .permitAll()

                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/voluntariado/vagas/*/disponibilidade",
                                                                "/geocoding/location",
                                                                "/osc/consultar-cnpj/**",
                                                                "/osc/{id}")
                                                .permitAll()

                                                // Conteúdo público da ONG; as rotas de gestão permanecem autenticadas.
                                                .requestMatchers(
                                                                HttpMethod.GET,
                                                                "/post/publicos",
                                                                "/post/voluntariados",
                                                                "/post/catalogo/publicacoes",
                                                                "/post/catalogo/voluntariados",
                                                                "/post/osc/*/publicos",
                                                                "/post/osc/*/publicos/*")
                                                .permitAll()

                                                // Demais rotas exigem autenticação
                                                .anyRequest().authenticated())

                                .addFilterBefore(
                                                adminSessionAuthFilter,
                                                UsernamePasswordAuthenticationFilter.class)
                                .addFilterBefore(
                                                jwtAuthFilter,
                                                UsernamePasswordAuthenticationFilter.class);

                return http.build();
        }
}
