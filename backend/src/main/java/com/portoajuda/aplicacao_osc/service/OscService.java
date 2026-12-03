package com.portoajuda.aplicacao_osc.service;

import com.portoajuda.aplicacao_osc.dto.request.RequestNewMembroDTO;
import com.portoajuda.aplicacao_osc.admin.AdminAuthorizationService;
import com.portoajuda.aplicacao_osc.admin.AdminPermission;
import com.portoajuda.aplicacao_osc.dto.request.RequestOscDTO;
import com.portoajuda.aplicacao_osc.dto.request.UpdateOscDTO;
import com.portoajuda.aplicacao_osc.dto.response.Coordenadas;
import com.portoajuda.aplicacao_osc.dto.response.ConsultaCnpjDTO;
import com.portoajuda.aplicacao_osc.dto.response.ResponseOscDTO;
import com.portoajuda.aplicacao_osc.dto.response.OscListagemDTO;
import com.portoajuda.aplicacao_osc.dto.response.OscMembroDTO;
import com.portoajuda.aplicacao_osc.dto.response.OscUsuarioDTO;
import com.portoajuda.aplicacao_osc.dto.response.OscPerfilDTO;
import com.portoajuda.aplicacao_osc.dto.response.OscEdicaoDTO;
import com.portoajuda.aplicacao_osc.entity.*;
import com.portoajuda.aplicacao_osc.enums.CargoOsc;
import com.portoajuda.aplicacao_osc.enums.CausaSocial;
import com.portoajuda.aplicacao_osc.enums.OrigemDesativacao;
import com.portoajuda.aplicacao_osc.enums.StatusOsc;
import com.portoajuda.aplicacao_osc.repository.OscMembrosRepository;
import com.portoajuda.aplicacao_osc.repository.OscRepository;
import com.portoajuda.aplicacao_osc.repository.RoleRepository;
import com.portoajuda.aplicacao_osc.repository.StripeAccountRepository;
import com.portoajuda.aplicacao_osc.repository.UsuarioRepository;
import com.portoajuda.aplicacao_osc.utils.Cnpj;
import com.portoajuda.aplicacao_osc.utils.Email;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class OscService {

    private static final Logger log = LoggerFactory.getLogger(OscService.class);
    private static final Set<String> AREAS_GEOGRAFICAS = Set.of(
            "bairro", "cidade", "municipal", "regional", "estadual", "nacional", "internacional");

    private final OscRepository oscRepository;
    private final UsuarioRepository usuarioRepository;
    private final RoleRepository roleRepository;
    private final OscMembrosRepository membrosRepository;
    private final GeocodingService geocodingService;
    private final ValidacaoCnpjOscService validacaoCnpjOscService;
    private final OscPersistenciaService persistenciaService;
    private final SupabaseStorageService supabaseStorageService;
    private final LimpezaService limpezaService;
    private final AdminAuthorizationService adminAuthorization;
    @Autowired(required = false)
    private ContentReportService contentReports;
    @Autowired(required = false)
    private ModerationPointsService moderationPoints;
    @Autowired(required = false)
    private VerificacaoRepresentanteService verificationService;
    @Autowired(required = false)
    private ManagedImageCleanupService managedImageCleanup;
    @Autowired(required = false)
    private StripeAccountRepository stripeAccountRepository;

    // =====================================================
    // PERMISSÕES
    // =====================================================

    public CargoOsc obterCargoUsuario(Osc osc, Usuario usuario) {

        if (usuario == null || usuario.getId() == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Autenticação necessária.");
        }

        Integer criadorId = osc.getUsuario() == null ? null : osc.getUsuario().getId();
        OscMembros vinculo = membrosRepository
                .findByOsc_IdAndUsuario_Id(osc.getId(), usuario.getId())
                .orElse(null);
        if (criadorId == null) {
            if (vinculo == null || vinculo.getCargoOsc() == CargoOsc.CRIADOR) {
                log.warn("A OSC {} não possui criador original e o vínculo do usuário não é válido.", osc.getId());
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "O vínculo desta organização está inconsistente.");
            }
            return vinculo.getCargoOsc();
        }
        boolean donoOriginal = criadorId.equals(usuario.getId());
        if (vinculo == null) {
            if (donoOriginal) {
                log.warn("Criador sem vínculo de membro na OSC {} para usuário {}.",
                        osc.getId(), usuario.getId());
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "O vínculo do criador desta organização está inconsistente.");
            }
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Você não pertence a esta organização.");
        }
        if (donoOriginal && vinculo.getCargoOsc() != CargoOsc.CRIADOR) {
            log.warn("Vínculo do criador inconsistente para a OSC {} e usuário {}.",
                    osc.getId(), usuario.getId());
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "O vínculo do criador desta organização está inconsistente.");
        }
        if (!donoOriginal && vinculo.getCargoOsc() == CargoOsc.CRIADOR) {
            log.warn("Cargo CRIADOR inconsistente para a OSC {} e usuário {}.",
                    osc.getId(), usuario.getId());
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "O vínculo do criador desta organização está inconsistente.");
        }

        return vinculo.getCargoOsc();
    }

    private void exigirCargo(
            Osc osc,
            Usuario usuario,
            CargoOsc... cargosPermitidos) {

        if (osc.isArquivada()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Organização não encontrada.");
        }

        CargoOsc cargo = obterCargoUsuario(osc, usuario);

        for (CargoOsc permitido : cargosPermitidos) {
            if (cargo == permitido) {
                return;
            }
        }

        throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Você não possui permissão para realizar esta ação.");
    }

    // =====================================================
    // CADASTRO
    // =====================================================

    public ResponseOscDTO create(
            RequestOscDTO oscDTO,
            Usuario usuarioAuth,
            MultipartFile logo) {
        return create(oscDTO, usuarioAuth, logo, null);
    }

    public ResponseOscDTO create(
            RequestOscDTO oscDTO,
            Usuario usuarioAuth,
            MultipartFile logo,
            String representacao) {

        if (usuarioAuth == null || usuarioAuth.getId() == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Entre na sua conta antes de cadastrar uma OSC.");
        }
        if(moderationPoints!=null) moderationPoints.requireBusinessMutationAllowed(usuarioAuth.getId(),null);
        String representacaoValidada = verificationService == null
                ? null : verificationService.validateRegistrationRepresentation(representacao);
        SupabaseStorageService.ArquivoEnviado arquivoLogo = null;

        try {
            Cnpj cnpj = new Cnpj(oscDTO.cnpj());
            if (oscRepository.existsByCnpj(cnpj)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Já existe uma organização cadastrada com este CNPJ.");
            }

            validarCnpjNoCadastro(oscDTO.cnpj());

            Coordenadas coordenadas = geocodingService.buscarCoordenadas(
                    oscDTO.pais(),
                    oscDTO.estado(),
                    oscDTO.cep(),
                    oscDTO.cidade(),
                    oscDTO.rua(),
                    oscDTO.numero());

            if (logo != null && !logo.isEmpty()) {
                try {
                    arquivoLogo = supabaseStorageService.enviarLogoOsc(
                            usuarioAuth.getId(),
                            obterBytes(logo),
                            logo.getContentType());

                } catch (IllegalArgumentException erro) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            erro.getMessage());

                } catch (RestClientException erro) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_GATEWAY,
                            "Não foi possível salvar a logo agora. Tente novamente.",
                            erro);
                }
            }

            return persistenciaService.salvar(
                    oscDTO,
                    usuarioAuth.getId(),
                    coordenadas,
                    arquivoLogo == null ? null : arquivoLogo.url(),
                    representacaoValidada);

        } catch (ResponseStatusException erro) {
            removerLogoSeNecessario(arquivoLogo);
            throw erro;
        } catch (IllegalArgumentException erro) {
            removerLogoSeNecessario(arquivoLogo);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Os dados do cadastro são inválidos.");
        } catch (RuntimeException erro) {
            removerLogoSeNecessario(arquivoLogo);
            if (!isDatabaseFailure(erro)) {
                log.error("Falha inesperada no cadastro de ONG; tipo={}", erro.getClass().getSimpleName());
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "Não foi possível concluir o cadastro da ONG. Tente novamente mais tarde.");
            }

            if (cnpjJaExisteAposFalha(oscDTO.cnpj())) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Já existe uma organização cadastrada com este CNPJ.");
            }

            String constraint = constraintName(erro);
            logDatabaseFailure(erro, constraint);
            if (isCauseTaxonomyConstraint(constraint)) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "O banco ainda não está sincronizado com a taxonomia de causas. Tente novamente mais tarde.");
            }
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Não foi possível concluir o cadastro da ONG. Tente novamente mais tarde.");
        }
    }

    private boolean cnpjJaExisteAposFalha(String valor) {
        try {
            return oscRepository.existsByCnpj(new Cnpj(valor));
        } catch (RuntimeException erroConsulta) {
            log.warn("Não foi possível revalidar duplicidade de CNPJ após falha; tipo={}",
                    erroConsulta.getClass().getSimpleName());
            return false;
        }
    }

    private boolean isDatabaseFailure(Throwable erro) {
        for (Throwable atual = erro; atual != null; atual = atual.getCause()) {
            if (atual instanceof DataAccessException
                    || atual instanceof TransactionException
                    || atual instanceof SQLException) {
                return true;
            }
        }
        return false;
    }

    private String constraintName(Throwable erro) {
        for (Throwable atual = erro; atual != null; atual = atual.getCause()) {
            if (atual instanceof org.hibernate.exception.ConstraintViolationException violation) {
                return violation.getConstraintName();
            }
            if (atual instanceof org.postgresql.util.PSQLException postgresError
                    && postgresError.getServerErrorMessage() != null) {
                return postgresError.getServerErrorMessage().getConstraint();
            }
        }
        return null;
    }

    private String sqlState(Throwable erro) {
        for (Throwable atual = erro; atual != null; atual = atual.getCause()) {
            if (atual instanceof SQLException sqlError && sqlError.getSQLState() != null) {
                return sqlError.getSQLState();
            }
        }
        return "unknown";
    }

    private boolean isCauseTaxonomyConstraint(String constraint) {
        return "osc_causas_causa_check".equals(constraint)
                || "osc_causas_causa_principal_check".equals(constraint)
                || "ck_osc_causas_causa".equals(constraint)
                || "ck_osc_causas_principal".equals(constraint)
                || "ck_osc_causas_sem_repetir_principal".equals(constraint);
    }

    private void logDatabaseFailure(Throwable erro, String constraint) {
        log.error("Falha de persistência no cadastro de ONG; tipo={} sqlState={} constraint={}",
                erro.getClass().getSimpleName(), sqlState(erro),
                constraint == null ? "unknown" : constraint);
    }

    private void validarCnpjNoCadastro(String cnpj) {

        ConsultaCnpjDTO consulta;

        try {
            consulta = validacaoCnpjOscService.validar(cnpj);

        } catch (IllegalStateException erro) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Não foi possível validar o CNPJ agora. Tente novamente mais tarde.",
                    erro);
        }

        String solicitado = new Cnpj(cnpj).getCnpj();
        String consultado;
        try {
            consultado = consulta == null || consulta.cnpj() == null
                    ? ""
                    : new Cnpj(consulta.cnpj()).getCnpj();
        } catch (IllegalArgumentException erroCnpjExterno) {
            consultado = "";
        }

        if (!solicitado.equals(consultado)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "A consulta externa não confirmou o CNPJ informado.");
        }

        if (!consulta.elegivel()) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    consulta.motivo() == null
                            ? "O CNPJ não atende aos critérios de cadastro."
                            : consulta.motivo());
        }
    }

    private byte[] obterBytes(MultipartFile arquivo) {

        try {
            return arquivo.getBytes();

        } catch (IOException erro) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Não foi possível ler o arquivo de logo enviado.",
                    erro);
        }
    }

    private void removerLogoSeNecessario(
            SupabaseStorageService.ArquivoEnviado logo) {

        if (logo == null) {
            return;
        }

        try {
            // A commit error can have an ambiguous client-side outcome. Keep an
            // object that the database actually references; remove only an orphan.
            if (oscRepository.existsByLogo(logo.url())) {
                return;
            }
            supabaseStorageService.removerLogoOsc(logo.caminho());

        } catch (RuntimeException erroLimpeza) {
            log.warn("Não foi possível confirmar/limpar logo após falha no cadastro; tipo={}",
                    erroLimpeza.getClass().getSimpleName());
        }
    }

    @Transactional
    public String atualizarLogo(Integer oscId, Usuario actor, MultipartFile file) {
        if (moderationPoints != null) moderationPoints.requireBusinessMutationAllowed(actor == null ? null : actor.getId(), oscId);
        Osc osc = oscRepository.findForUpdateById(oscId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organização não encontrada."));
        if (moderationPoints != null) moderationPoints.requireBusinessMutationAllowed(null, oscId);
        exigirCargo(osc, actor, CargoOsc.CRIADOR, CargoOsc.ADMINISTRADOR, CargoOsc.EDITOR);
        if (file == null || file.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecione uma imagem.");
        byte[] bytes;
        try { bytes = file.getBytes(); }
        catch (IOException error) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Não foi possível ler a imagem."); }

        String previous = osc.getLogo();
        SupabaseStorageService.ArquivoEnviado uploaded;
        try { uploaded = supabaseStorageService.enviarLogoOsc(actor.getId(), bytes, file.getContentType()); }
        catch (IllegalArgumentException error) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, error.getMessage()); }
        catch (RestClientException error) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Não foi possível enviar a imagem agora. Tente novamente."); }
        if (managedImageCleanup != null) managedImageCleanup.afterRollback(uploaded.url());
        osc.setLogo(uploaded.url());
        oscRepository.save(osc);
        if (managedImageCleanup != null && !java.util.Objects.equals(previous, uploaded.url())) {
            managedImageCleanup.afterCommitIfUnreferenced(previous);
        }
        return uploaded.url();
    }

    @Transactional
    public void removerLogo(Integer oscId, Usuario actor) {
        if (moderationPoints != null) moderationPoints.requireBusinessMutationAllowed(actor == null ? null : actor.getId(), oscId);
        Osc osc = oscRepository.findForUpdateById(oscId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organização não encontrada."));
        if (moderationPoints != null) moderationPoints.requireBusinessMutationAllowed(null, oscId);
        exigirCargo(osc, actor, CargoOsc.CRIADOR, CargoOsc.ADMINISTRADOR, CargoOsc.EDITOR);
        String previous = osc.getLogo();
        if (previous == null || previous.isBlank()) return;
        osc.setLogo(null);
        oscRepository.save(osc);
        if (managedImageCleanup != null) managedImageCleanup.afterCommitIfUnreferenced(previous);
    }

    // =====================================================
    // ATUALIZAÇÃO DA OSC
    // CRIADOR, ADMINISTRADOR E EDITOR
    // =====================================================

    @Transactional
    public OscEdicaoDTO update(UpdateOscDTO updateOscDTO, Usuario usuario) {

        if(moderationPoints!=null&&usuario!=null) moderationPoints.requireBusinessMutationAllowed(usuario.getId(),null);

        Osc osc = oscRepository.findForUpdateByCnpj(
                new Cnpj(updateOscDTO.cnpj()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "CNPJ não encontrado."));
        if(moderationPoints!=null) moderationPoints.requireBusinessMutationAllowed(null,osc.getId());

        exigirCargo(
                osc,
                usuario,
                CargoOsc.CRIADOR,
                CargoOsc.ADMINISTRADOR,
                CargoOsc.EDITOR);

        validarCamposIdentidadeImutaveis(updateOscDTO, osc);

        osc.setDescricao(updateOscDTO.descricao());
        osc.setEmail(new Email(updateOscDTO.email()));
        osc.setTelefone(updateOscDTO.telefone());
        osc.setSite(updateOscDTO.site());

        if (updateOscDTO.descricaoCurta() != null) {
            atualizarCamposEditaveis(updateOscDTO, osc);
        }

        if (updateOscDTO.causaPrincipal() != null
                || updateOscDTO.causasSecundarias() != null) {

            CausaSocial causaPrincipal = updateOscDTO.causaPrincipal() == null
                    ? osc.getCausaPrincipal()
                    : updateOscDTO.causaPrincipal();

            Set<CausaSocial> causasSecundarias = updateOscDTO.causasSecundarias() == null
                    ? new HashSet<>(osc.getCausasSecundarias())
                    : new HashSet<>(updateOscDTO.causasSecundarias());

            if (causasSecundarias.contains(null)) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "As causas secundárias não podem conter valores nulos.");
            }

            if (causaPrincipal != null
                    && causasSecundarias.contains(causaPrincipal)) {

                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "A causa principal não pode aparecer entre as causas secundárias.");
            }
            if (causaPrincipal == null && causasSecundarias.isEmpty()) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "Selecione pelo menos uma causa para a organização.");
            }

            osc.setCausasSociais(causaPrincipal, causasSecundarias);
        }

        if (updateOscDTO.ods() != null) {
            osc.setOds(validarOds(updateOscDTO.ods()));
        }

        oscRepository.save(osc);
        return OscEdicaoDTO.de(osc);
    }

    private void validarCamposIdentidadeImutaveis(UpdateOscDTO dados, Osc osc) {
        if (dados.nome() != null && !dados.nome().trim().equals(osc.getNome())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "O nome da organização não pode ser alterado por este formulário.");
        }
        if (dados.anoFundacao() != null && !java.util.Objects.equals(dados.anoFundacao(), osc.getAnoFundacao())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "O ano de fundação não pode ser alterado por este formulário.");
        }
        if (dados.causaPrincipal() != null && dados.causaPrincipal() != osc.getCausaPrincipal()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "A causa principal não pode ser alterada por este formulário.");
        }
    }

    private void atualizarCamposEditaveis(UpdateOscDTO dados, Osc osc) {
        if (dados.anoFundacao() != null && dados.anoFundacao() > java.time.LocalDate.now().getYear()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "O ano de fundação não pode estar no futuro.");
        }
        if ((dados.horarioAbertura() == null) != (dados.horarioFechamento() == null)
                || (dados.horarioAbertura() != null && !dados.horarioFechamento().isAfter(dados.horarioAbertura()))) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Informe horários de abertura e fechamento válidos.");
        }
        if (dados.causaPrincipal() != null && dados.causasSecundarias() != null
                && dados.causasSecundarias().contains(dados.causaPrincipal())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "A causa principal não pode aparecer entre as causas secundárias.");
        }
        if (dados.causasSecundarias() != null && dados.causasSecundarias().stream().anyMatch(java.util.Objects::isNull)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "As causas secundárias não podem conter valores nulos.");
        }
        String areaNormalizada = dados.areaGeografica() == null ? "" : dados.areaGeografica().trim().toLowerCase(java.util.Locale.ROOT);
        if (!AREAS_GEOGRAFICAS.contains(areaNormalizada)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "A área geográfica selecionada é inválida.");
        }

        boolean enderecoAlterado = !java.util.Objects.equals(osc.getPais(), dados.pais())
                || !java.util.Objects.equals(osc.getEstado(), dados.estado())
                || !java.util.Objects.equals(osc.getCep(), dados.cep())
                || !java.util.Objects.equals(osc.getCidade(), dados.cidade())
                || !java.util.Objects.equals(osc.getRua(), dados.rua())
                || !java.util.Objects.equals(osc.getNumero(), dados.numero());
        if (enderecoAlterado) {
            Coordenadas coordenadas = geocodingService.buscarCoordenadas(
                    dados.pais(), dados.estado(), dados.cep(), dados.cidade(), dados.rua(), dados.numero());
            osc.setLatitude(coordenadas.latitude());
            osc.setLongitude(coordenadas.longitude());
        }

        if (dados.descricaoCurta() != null) osc.setDescricaoCurta(dados.descricaoCurta().trim());
        osc.setWhatsapp(limparOpcional(dados.whatsapp()));
        osc.setLinkedin(limparOpcional(dados.linkedin()));
        osc.setInstagram(limparOpcional(dados.instagram()));
        osc.setYoutube(limparOpcional(dados.youtube()));
        osc.setAreaGeografica(areaNormalizada);
        osc.setPais(dados.pais().trim());
        osc.setEstado(limparOpcional(dados.estado()));
        osc.setCidade(dados.cidade().trim());
        osc.setCep(dados.cep().trim());
        osc.setBairro(dados.bairro().trim());
        osc.setRua(dados.rua().trim());
        osc.setNumero(limparOpcional(dados.numero()));
        osc.setComplemento(limparOpcional(dados.complemento()));
        osc.setDiasHorariosFuncionamento(limparOpcional(dados.diasHorariosFuncionamento()));
        osc.setHorarioAbertura(dados.horarioAbertura());
        osc.setHorarioFechamento(dados.horarioFechamento());
        osc.setAtendimentoPresencial(dados.atendimentoPresencial());
        osc.setAtendimentoOnline(dados.atendimentoOnline());
        osc.setNecessitaAgendamento(dados.necessitaAgendamento());
        osc.setAceitaVoluntarios(dados.aceitaVoluntarios());
        osc.setFrequenciaVoluntariado(limparOpcional(dados.frequenciaVoluntariado()));
        osc.setIdadeMinimaVoluntario(dados.idadeMinimaVoluntario());
        osc.setProcessoSeletivoVoluntario(dados.processoSeletivoVoluntario());
        osc.setEmiteCertificadoVoluntario(dados.emiteCertificadoVoluntario());
        osc.setAtividadesVoluntariado(limparOpcional(dados.atividadesVoluntariado()));
    }

    private String limparOpcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private Set<Integer> validarOds(Set<Integer> valores) {

        Set<Integer> ods = valores == null
                ? new HashSet<>()
                : new HashSet<>(valores);

        if (ods.stream().anyMatch(
                numero -> numero == null || numero < 1 || numero > 17)) {

            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Selecione somente ODS de 1 a 17.");
        }

        return ods;
    }

    // =====================================================
    // EXCLUSÃO DA OSC
    // CRIADOR E ADMINISTRADOR
    // =====================================================

    @Transactional
    public void delete(Integer oscId, Usuario usuario) {

        if(moderationPoints!=null) moderationPoints.requireBusinessMutationAllowed(usuario==null?null:usuario.getId(),oscId);

        Osc osc = oscRepository.findForUpdateById(oscId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Organização não encontrada."));

        CargoOsc cargo = obterCargoUsuario(osc, usuario);
        if (cargo != CargoOsc.CRIADOR && cargo != CargoOsc.ADMINISTRADOR) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Você não possui permissão para arquivar esta organização.");
        }

        limpezaService.excluirOscGerenciada(osc, usuario, cargo.name());
    }

    // =====================================================
    // ADICIONAR MEMBRO
    // CRIADOR E ADMINISTRADOR
    // =====================================================

    @Transactional
    public void addMembro(
            Integer oscId,
            Usuario usuario,
            RequestNewMembroDTO newMembroDTO) {

        if(moderationPoints!=null) moderationPoints.requireBusinessMutationAllowed(usuario==null?null:usuario.getId(),oscId);

        Osc osc = oscRepository.findForUpdateById(oscId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Organização não encontrada."));

        exigirCargo(
                osc,
                usuario,
                CargoOsc.CRIADOR,
                CargoOsc.ADMINISTRADOR);

        CargoOsc novoCargo = newMembroDTO.cargo();

        if (novoCargo == null || novoCargo == CargoOsc.CRIADOR) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "O cargo informado não pode ser atribuído.");
        }

        Usuario novoMembro = usuarioRepository
                .findByEmail(new Email(newMembroDTO.email()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Usuário não encontrado."));

        if (novoMembro.getId().equals(usuario.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Você não pode atribuir um cargo a si mesmo.");
        }

        if (membrosRepository.findByOsc_IdAndUsuario_Id(oscId, novoMembro.getId()).isPresent()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Esse usuário já pertence a esta organização.");
        }

        Role role = roleRepository.findByNome("OSC")
                .orElseThrow(() -> new IllegalStateException(
                        "Role OSC não encontrada."));

        novoMembro.getRoles().add(role);

        OscMembros membroOsc = new OscMembros();
        membroOsc.setOsc(osc);
        membroOsc.setUsuario(novoMembro);
        membroOsc.inicializarId();
        membroOsc.setCargoOsc(novoCargo);
        membroOsc.setDataCriacao(LocalDateTime.now());

        membrosRepository.save(membroOsc);
    }

    // =====================================================
    // REMOVER MEMBRO
    // CRIADOR E ADMINISTRADOR
    // =====================================================

    @Transactional
    public void removeMembro(
            Integer oscId,
            Usuario usuario,
            Email email) {

        if(moderationPoints!=null) moderationPoints.requireBusinessMutationAllowed(usuario==null?null:usuario.getId(),oscId);

        Osc osc = oscRepository.findForUpdateById(oscId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Organização não encontrada."));

        exigirCargo(
                osc,
                usuario,
                CargoOsc.CRIADOR,
                CargoOsc.ADMINISTRADOR);

        OscMembros membroOsc = membrosRepository
                .findByOsc_IdAndUsuario_Email(oscId, email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Membro não encontrado nesta organização."));

        Integer criadorId = osc.getUsuario() == null ? null : osc.getUsuario().getId();
        if (criadorId != null && criadorId.equals(membroOsc.getUsuario().getId())) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "O criador da organização não pode ser removido.");
        }

        CargoOsc cargoSolicitante = obterCargoUsuario(osc, usuario);
        if (membroOsc.getCargoOsc() == CargoOsc.ADMINISTRADOR
                && cargoSolicitante != CargoOsc.CRIADOR) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Somente o criador pode remover outro administrador.");
        }

        membrosRepository.delete(membroOsc);
    }

    @Transactional
    public void alterarCargoMembro(
            Integer oscId,
            Integer usuarioId,
            Usuario solicitante,
            CargoOsc novoCargo) {

        if(moderationPoints!=null) moderationPoints.requireBusinessMutationAllowed(solicitante==null?null:solicitante.getId(),oscId);

        if (novoCargo == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cargo obrigatório.");
        }

        Osc osc = oscRepository.findForUpdateById(oscId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Organização não encontrada."));
        CargoOsc cargoSolicitante = obterCargoUsuario(osc, solicitante);
        if (usuarioId.equals(solicitante.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Você não pode alterar o próprio cargo.");
        }

        OscMembros destino = membrosRepository.findByOsc_IdAndUsuario_Id(oscId, usuarioId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Membro não encontrado nesta organização."));

        if (novoCargo == CargoOsc.CRIADOR) {
            if (cargoSolicitante != CargoOsc.CRIADOR) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Somente o criador pode transferir o cargo de criador.");
            }
            if (destino.getCargoOsc() == CargoOsc.CRIADOR) {
                log.warn("Foi encontrado mais de um vínculo CRIADOR na OSC {}.", oscId);
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Os vínculos de criador desta organização estão inconsistentes.");
            }
            transferirCriador(osc, solicitante, destino);
            return;
        }

        exigirCargo(osc, solicitante, CargoOsc.CRIADOR, CargoOsc.ADMINISTRADOR);
        if (destino.getCargoOsc() == CargoOsc.CRIADOR) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "O criador atual só pode ser alterado pela transferência de titularidade.");
        }
        if (destino.getCargoOsc() == CargoOsc.ADMINISTRADOR
                && novoCargo != CargoOsc.ADMINISTRADOR
                && cargoSolicitante != CargoOsc.CRIADOR) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Somente o criador pode rebaixar outro administrador.");
        }

        destino.setCargoOsc(novoCargo);
        membrosRepository.save(destino);
    }

    private void transferirCriador(Osc osc, Usuario criadorAtual, OscMembros novoCriador) {
        OscMembros vinculoAtual = membrosRepository
                .findByOsc_IdAndUsuario_Id(osc.getId(), criadorAtual.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "O vínculo do criador desta organização está inconsistente."));

        if (osc.getUsuario() == null
                || !criadorAtual.getId().equals(osc.getUsuario().getId())
                || vinculoAtual.getCargoOsc() != CargoOsc.CRIADOR) {
            log.warn("Tentativa de transferir uma OSC com vínculo de criador inconsistente: {}.", osc.getId());
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "O vínculo do criador desta organização está inconsistente.");
        }

        // A transferência mantém o titular anterior na OSC como administrador.
        vinculoAtual.setCargoOsc(CargoOsc.ADMINISTRADOR);
        novoCriador.setCargoOsc(CargoOsc.CRIADOR);
        osc.setUsuario(novoCriador.getUsuario());
        membrosRepository.save(vinculoAtual);
        membrosRepository.save(novoCriador);
        oscRepository.save(osc);
    }

    // =====================================================
    // CONSULTAS PÚBLICAS
    // =====================================================

    @Transactional(readOnly = true)
    public OscPerfilDTO buscarPerfilPublico(Integer id) {

        Osc osc = oscRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Organização não encontrada."));

        if (osc.isArquivada() || osc.getStatus() != StatusOsc.ATIVA
                || protecaoAtiva("OSC", osc.getId())
                || (verificationService != null && !verificationService.isPubliclyEligible(osc.getId()))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Organização não encontrada.");
        }

        return OscPerfilDTO.de(osc, temContaStripe(osc.getId()));
    }

    @Transactional(readOnly = true)
    public OscPerfilDTO buscarPerfilPrivado(Integer id, Usuario solicitante) {
        Osc osc = oscRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Organização não encontrada."));

        if (solicitante == null || solicitante.getId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Autenticação necessária.");
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean hasPrivilegedSession = adminAuthorization.hasValidPrivilegedSession(authentication);
        boolean canReadPrivateAsPlatformAdmin = hasPrivilegedSession
                && adminAuthorization.hasPermission(authentication, AdminPermission.ORG_READ_PRIVATE);
        if (canReadPrivateAsPlatformAdmin) {
            AdminPermission statusPermission = osc.isArquivada()
                    ? AdminPermission.ORG_RESTORE_ARCHIVED
                    : osc.getStatus() == StatusOsc.ATIVA
                            ? AdminPermission.ORG_DEACTIVATE
                            : AdminPermission.ORG_REACTIVATE;
            boolean podeAdministrarStatus = adminAuthorization.hasPermission(authentication, statusPermission);
            return OscPerfilDTO.dePrivado(osc, false, podeAdministrarStatus, temContaStripe(osc.getId()));
        }

        CargoOsc cargo = obterCargoUsuario(osc, solicitante);
        boolean podeAlterarStatus = cargo == CargoOsc.CRIADOR || cargo == CargoOsc.ADMINISTRADOR;
        if (osc.isArquivada() || osc.getStatus() == StatusOsc.INATIVA) {
            OrigemDesativacao origem = osc.getOrigemUltimaDesativacao();
            podeAlterarStatus = podeAlterarStatus
                    && (origem == null || origem == OrigemDesativacao.ONG);
        }
        return OscPerfilDTO.dePrivado(osc, podeAlterarStatus, false, temContaStripe(osc.getId()));
    }

    private boolean temContaStripe(Integer oscId) {
        return stripeAccountRepository != null
                && stripeAccountRepository.findByOscId(oscId)
                        .map(account -> account.getStripeAccountId() != null
                                && !account.getStripeAccountId().isBlank())
                        .orElse(false);
    }

    @Transactional(readOnly = true)
    public Page<OscListagemDTO> viewAll(Pageable pageable) {
        int page = pageable == null ? 0 : Math.max(0, pageable.getPageNumber());
        int size = pageable == null ? 24 : Math.min(Math.max(1, pageable.getPageSize()), 24);
        boolean reportingEnabled = contentReports != null && contentReports.isEnabled();
        boolean verificationEnabled = verificationService != null && verificationService.isEnabled();
        if (reportingEnabled && verificationEnabled) {
            return oscRepository.findAllPublicasVerificadasSemBloqueio(StatusOsc.ATIVA.name(), PageRequest.of(page, size))
                    .map(OscListagemDTO::de);
        }
        if (reportingEnabled) {
            // The native query owns its stable SQL ordering; Spring must not append entity-property names as SQL columns.
            return oscRepository.findAllPublicasSemBloqueio(StatusOsc.ATIVA.name(), PageRequest.of(page, size))
                    .map(OscListagemDTO::de);
        }
        if (verificationEnabled) {
            return oscRepository.findAllPublicasVerificadas(StatusOsc.ATIVA.name(), PageRequest.of(page, size))
                    .map(OscListagemDTO::de);
        }
        Pageable boundedPage = PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("dataCriacao"), Sort.Order.desc("id")));
        return oscRepository.findAllByStatusAndDataArquivamentoIsNull(StatusOsc.ATIVA, boundedPage)
                .map(OscListagemDTO::de);
    }

    private boolean protecaoAtiva(String tipo, Integer id) {
        return contentReports != null && contentReports.isBlocked(tipo, id);
    }

    @Transactional(readOnly = true)
    public List<OscUsuarioDTO> listarDoUsuario(Usuario usuario) {

        if (usuario == null || usuario.getId() == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Autenticação necessária.");
        }

        List<OscMembros> vinculos = membrosRepository
                .findAllByUsuario_IdOrderByOsc_NomeAsc(usuario.getId());
        Set<Integer> oscsValidas = new java.util.HashSet<>();
        for (OscMembros vinculo : vinculos) {
            Osc osc = vinculo.getOsc();
            if (osc.getUsuario() == null || osc.getUsuario().getId() == null) {
                if (vinculo.getCargoOsc() == CargoOsc.CRIADOR) {
                    log.warn("A OSC {} não possui criador, mas ainda tem vínculo CRIADOR.", osc.getId());
                    continue;
                }
                oscsValidas.add(osc.getId());
                continue;
            }
            boolean criadorOriginal = osc.getUsuario().getId().equals(usuario.getId());
            boolean consistente = criadorOriginal
                    ? vinculo.getCargoOsc() == CargoOsc.CRIADOR
                    : vinculo.getCargoOsc() != CargoOsc.CRIADOR;
            if (!consistente) {
                log.warn("Vínculo de membro inconsistente para a OSC {} e usuário {}.",
                        osc.getId(), usuario.getId());
                continue;
            }
            oscsValidas.add(osc.getId());
        }

        for (Osc osc : oscRepository.findAllByUsuario_IdOrderByNomeAsc(usuario.getId())) {
            boolean temVinculoCriador = vinculos.stream().anyMatch(vinculo ->
                    vinculo.getOsc().getId().equals(osc.getId())
                            && vinculo.getCargoOsc() == CargoOsc.CRIADOR);
            if (!temVinculoCriador) {
                log.warn("Criador sem vínculo CRIADOR na OSC {} para usuário {}.",
                        osc.getId(), usuario.getId());
                oscsValidas.remove(osc.getId());
            }
        }

        return vinculos.stream()
                .filter(vinculo -> oscsValidas.contains(vinculo.getOsc().getId()))
                .map(vinculo -> new OscUsuarioDTO(
                        vinculo.getOsc().getId(),
                        vinculo.getOsc().getNome(),
                        vinculo.getOsc().getLogo(),
                        vinculo.getCargoOsc(),
                        vinculo.getOsc().getStatus(),
                        vinculo.getOsc().isArquivada()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OscMembroDTO> listarMembros(Integer oscId, Usuario solicitante) {
        Osc osc = oscRepository.findById(oscId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Organização não encontrada."));
        exigirCargo(osc, solicitante, CargoOsc.values());
        return membrosRepository.findAllByOsc_IdOrderByUsuario_NomeAsc(oscId)
                .stream()
                .map(OscMembroDTO::de)
                .toList();
    }

    @Transactional(readOnly = true)
    public OscEdicaoDTO buscarDadosEdicao(Integer oscId, Usuario solicitante) {
        Osc osc = oscRepository.findById(oscId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Organização não encontrada."));
        exigirCargo(osc, solicitante, CargoOsc.values());
        return OscEdicaoDTO.de(osc);
    }
}
