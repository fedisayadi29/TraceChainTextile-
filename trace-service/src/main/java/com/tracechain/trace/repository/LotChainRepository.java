package com.tracechain.trace.repository;

import com.tracechain.trace.model.LotChain;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LotChainRepository extends JpaRepository<LotChain, String> {

    /**
     * Crée la tête de chaîne si elle n'existe pas encore (idempotent). En cas d'appels
     * simultanés pour un nouveau lot, PostgreSQL fait attendre le second INSERT jusqu'à la
     * validation du premier, puis l'ignore : aucune erreur de doublon.
     */
    @Modifying
    @Query(value = """
            INSERT INTO lot_chain (lot_id, last_sequence, last_hash, updated_at)
            VALUES (:lotId, -1, 'GENESIS', :now)
            ON CONFLICT (lot_id) DO NOTHING
            """, nativeQuery = true)
    void insertIfAbsent(@Param("lotId") String lotId, @Param("now") Instant now);

    /** Lit la tête de chaîne en posant un verrou exclusif (SELECT ... FOR UPDATE). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from LotChain c where c.lotId = :lotId")
    Optional<LotChain> findForUpdate(@Param("lotId") String lotId);
}
