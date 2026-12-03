
package com.portoajuda.aplicacao_osc.repository;

import com.portoajuda.aplicacao_osc.entity.CandidaturasVoluntariado;
import com.portoajuda.aplicacao_osc.enums.StatusCandidatura;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CandidaturasVoluntariadoRepository
        extends JpaRepository<CandidaturasVoluntariado, Integer> {

    boolean existsByVaga_IdAndUsuario_IdAndStatusIn(
            Integer vagaId, Integer usuarioId, java.util.Collection<StatusCandidatura> status);

    long countByVaga_IdAndStatus(Integer vagaId, StatusCandidatura status);

    @EntityGraph(attributePaths = {"vaga", "vaga.post", "usuario"})
    java.util.List<CandidaturasVoluntariado> findAllByVaga_IdOrderByIdAsc(Integer vagaId);

    @EntityGraph(attributePaths = {"vaga", "vaga.post", "usuario"})
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CandidaturasVoluntariado c WHERE c.vaga.id=:vagaId ORDER BY c.id")
    java.util.List<CandidaturasVoluntariado> findAllByVagaIdForUpdate(@Param("vagaId") Integer vagaId);

    java.util.Optional<CandidaturasVoluntariado> findFirstByVaga_IdAndUsuario_IdOrderByDataCandidaturaDesc(
            Integer vagaId, Integer usuarioId);

    @EntityGraph(attributePaths = {"vaga", "vaga.post", "vaga.post.osc"})
    java.util.List<CandidaturasVoluntariado> findAllByUsuario_IdOrderByDataCandidaturaDesc(Integer usuarioId);

    @EntityGraph(attributePaths = {"vaga", "vaga.post", "vaga.post.osc"})
    Page<CandidaturasVoluntariado> findAllByUsuario_IdOrderByDataCandidaturaDesc(Integer usuarioId, Pageable pageable);

    @EntityGraph(attributePaths = {"vaga", "vaga.post", "vaga.post.osc"})
    @Query(value = """
            SELECT c FROM CandidaturasVoluntariado c
             WHERE c.usuario.id = :usuarioId
               AND (:ano IS NULL OR YEAR(c.dataCandidatura) = :ano)
               AND (:mes IS NULL OR MONTH(c.dataCandidatura) = :mes)
               AND (:dia IS NULL OR DAY(c.dataCandidatura) = :dia)
             ORDER BY c.dataCandidatura DESC, c.id DESC
            """,
            countQuery = """
            SELECT COUNT(c) FROM CandidaturasVoluntariado c
             WHERE c.usuario.id = :usuarioId
               AND (:ano IS NULL OR YEAR(c.dataCandidatura) = :ano)
               AND (:mes IS NULL OR MONTH(c.dataCandidatura) = :mes)
               AND (:dia IS NULL OR DAY(c.dataCandidatura) = :dia)
            """)
    Page<CandidaturasVoluntariado> buscarHistoricoDoUsuario(
            @Param("usuarioId") Integer usuarioId,
            @Param("ano") Integer ano,
            @Param("mes") Integer mes,
            @Param("dia") Integer dia,
            Pageable pageable);

    @EntityGraph(attributePaths = {"vaga", "vaga.post", "usuario"})
    @Query(value = """
            SELECT c FROM CandidaturasVoluntariado c
             WHERE c.vaga.post.osc.id = :oscId
               AND (:status IS NULL OR c.status = :status)
             ORDER BY c.dataCandidatura DESC, c.id DESC
            """,
            countQuery = """
            SELECT COUNT(c) FROM CandidaturasVoluntariado c
             WHERE c.vaga.post.osc.id = :oscId
               AND (:status IS NULL OR c.status = :status)
            """)
    Page<CandidaturasVoluntariado> listarPorOscEStatus(
            @Param("oscId") Integer oscId,
            @Param("status") StatusCandidatura status,
            Pageable pageable);

    @EntityGraph(attributePaths = {"vaga", "vaga.post", "usuario"})
    @Query(value = """
            SELECT c FROM CandidaturasVoluntariado c
             WHERE c.vaga.post.osc.id = :oscId
               AND (:status IS NULL OR c.status = :status)
               AND (:vagaId IS NULL OR c.vaga.id = :vagaId)
             ORDER BY c.dataCandidatura DESC, c.id DESC
            """,
            countQuery = """
            SELECT COUNT(c) FROM CandidaturasVoluntariado c
             WHERE c.vaga.post.osc.id = :oscId
               AND (:status IS NULL OR c.status = :status)
               AND (:vagaId IS NULL OR c.vaga.id = :vagaId)
            """)
    Page<CandidaturasVoluntariado> listarPorOscVagaEStatus(@Param("oscId") Integer oscId,
            @Param("vagaId") Integer vagaId, @Param("status") StatusCandidatura status, Pageable pageable);

    @EntityGraph(attributePaths = {"vaga", "vaga.post", "usuario"})
    java.util.Optional<CandidaturasVoluntariado> findByIdAndVaga_Post_Osc_Id(Integer id, Integer oscId);

    @EntityGraph(attributePaths = {"vaga", "vaga.post", "vaga.post.osc"})
    java.util.Optional<CandidaturasVoluntariado> findByIdAndUsuario_Id(Integer id, Integer usuarioId);

    boolean existsByVaga_Id(Integer vagaId);

    @Modifying
    @Query("""
                DELETE FROM CandidaturasVoluntariado c
                WHERE c.usuario.id = :usuarioId
            """)
    int excluirPorUsuarioId(@Param("usuarioId") Integer usuarioId);

    @Modifying
    @Query("""
                DELETE FROM CandidaturasVoluntariado c
                WHERE c.vaga.post.osc.id = :oscId
            """)
    int excluirPorOscId(@Param("oscId") Integer oscId);
}
