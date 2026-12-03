package com.portoajuda.aplicacao_osc.repository;

import com.portoajuda.aplicacao_osc.entity.RefreshTokenConsumido;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface RefreshTokenConsumidoRepository extends JpaRepository<RefreshTokenConsumido, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshTokenConsumido> findByTokenHash(String tokenHash);
}
