package com.portoajuda.aplicacao_osc.service;

import com.portoajuda.aplicacao_osc.dto.request.RequestOscDTO;
import com.portoajuda.aplicacao_osc.dto.response.Coordenadas;
import com.portoajuda.aplicacao_osc.entity.Osc;
import com.portoajuda.aplicacao_osc.entity.Role;
import com.portoajuda.aplicacao_osc.entity.Usuario;
import com.portoajuda.aplicacao_osc.enums.CausaSocial;
import com.portoajuda.aplicacao_osc.repository.OscMembrosRepository;
import com.portoajuda.aplicacao_osc.repository.OscRepository;
import com.portoajuda.aplicacao_osc.repository.RoleRepository;
import com.portoajuda.aplicacao_osc.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.aop.framework.ProxyFactory;

import java.net.URI;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Opt-in real Spring transaction test, restricted to the local disposable PG port 6543. */
@EnabledIfEnvironmentVariable(named = "PORTO_AJUDA_POSTGRES_TEST", matches = "true")
class OscRegistrationTransactionPostgresIntegrationTest {

    @Test
    void flushConstraintFailureRollsBackNgoInsertThroughSpringProxy() {
        String url = requiredEnv("DB_URL");
        URI uri = URI.create(url.replaceFirst("^jdbc:postgresql:", "https:"));
        if (!Set.of("localhost", "127.0.0.1", "::1").contains(uri.getHost())
                || (uri.getPort() != -1 && uri.getPort() != 6543)) {
            throw new IllegalStateException("Este teste aceita somente PostgreSQL local descartavel na porta 6543.");
        }

        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                url, requiredEnv("DB_USER"), requiredEnv("DB_PASSWORD"));
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String schema = "pa_osc_tx_" + UUID.randomUUID().toString().replace("-", "");
        jdbc.execute("CREATE SCHEMA " + schema);
        try {
            jdbc.execute("CREATE TABLE " + schema + ".oscs (id INTEGER PRIMARY KEY)");
            jdbc.execute("""
                    CREATE TABLE %s.osc_causas (
                        id_osc INTEGER NOT NULL REFERENCES %s.oscs(id),
                        causa VARCHAR(255) NULL CONSTRAINT osc_causas_causa_check
                            CHECK (causa IS NULL OR causa IN ('EDUCACAO','SAUDE','MEIO_AMBIENTE','ANIMAIS',
                                'INCLUSAO_SOCIAL','ESPORTE','CULTURA','COMBATE_POBREZA')),
                        causa_principal VARCHAR(50) NULL CONSTRAINT osc_causas_causa_principal_check
                            CHECK (causa_principal IS NULL OR causa_principal IN ('EDUCACAO','SAUDE','MEIO_AMBIENTE',
                                'ANIMAIS','INCLUSAO_SOCIAL','ESPORTE','CULTURA','COMBATE_POBREZA'))
                    )
                    """.formatted(schema, schema));

            OscRepository oscRepository = mock(OscRepository.class);
            OscMembrosRepository members = mock(OscMembrosRepository.class);
            UsuarioRepository users = mock(UsuarioRepository.class);
            RoleRepository roles = mock(RoleRepository.class);
            Usuario user = new Usuario();
            ReflectionTestUtils.setField(user, "id", 7);
            ReflectionTestUtils.setField(user, "ativo", true);
            ReflectionTestUtils.setField(user, "emailVerificado", true);
            Role oscRole = new Role();
            oscRole.setNome("OSC");

            when(oscRepository.existsByCnpj(any())).thenReturn(false);
            when(users.findById(7)).thenReturn(Optional.of(user));
            when(roles.findByNome("OSC")).thenReturn(Optional.of(oscRole));
            when(oscRepository.save(any(Osc.class))).thenAnswer(invocation -> {
                Osc entity = invocation.getArgument(0);
                jdbc.update("INSERT INTO " + schema + ".oscs(id) VALUES (?)", 501);
                ReflectionTestUtils.setField(entity, "id", 501);
                return entity;
            });
            doAnswer(invocation -> {
                jdbc.update("INSERT INTO " + schema
                        + ".osc_causas(id_osc,causa,causa_principal) VALUES (501,?,?)",
                        "COMBATE_FOME", "EDUCACAO");
                return null;
            }).when(oscRepository).flush();

            OscPersistenciaService target = new OscPersistenciaService(oscRepository, members, users, roles);
            ProxyFactory proxyFactory = new ProxyFactory(target);
            proxyFactory.setProxyTargetClass(true);
            proxyFactory.addAdvice(new TransactionInterceptor(
                    new DataSourceTransactionManager(dataSource),
                    new AnnotationTransactionAttributeSource()));
            OscPersistenciaService proxied = (OscPersistenciaService) proxyFactory.getProxy();

            assertThrows(RuntimeException.class, () -> proxied.salvar(
                    registrationWithCause(CausaSocial.COMBATE_FOME), 7,
                    new Coordenadas(-23.5, -46.6), null));
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM " + schema + ".oscs", Integer.class));
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM " + schema + ".osc_causas", Integer.class));
        } finally {
            jdbc.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    private RequestOscDTO registrationWithCause(CausaSocial cause) {
        return new RequestOscDTO(
                "11222333000181", cause, Set.of(), null, Set.of(4),
                "Instituto Sintetico", "Apoio social", "Descricao institucional sintetica",
                2010, "sintetico@example.invalid", null, null, null, null, null, null,
                "cidade", "Brasil", "Sao Paulo", "Santos", "11000-000", "Centro",
                "Rua Sintetica", "10", null, Set.of("segunda"), null, null,
                false, true, null, true, null, null, null, null, null);
    }

    private String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " precisa estar definido para o teste PostgreSQL opt-in.");
        }
        return value;
    }
}
