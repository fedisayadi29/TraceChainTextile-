package com.tracechain.passport.repository;

import com.tracechain.passport.model.Passport;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PassportRepository extends JpaRepository<Passport, Long> {

    Optional<Passport> findByLotId(Long lotId);

    /**
     * Création idempotente : sans effet si le lot a déjà un passeport (contrainte uk_passport_lot).
     * Deux consultations simultanées ne peuvent donc plus provoquer de violation d'unicité.
     */
    @Modifying
    @Query(value = """
            INSERT INTO passport (lot_id, qr_payload, generated_at)
            VALUES (:lotId, :qrPayload, :generatedAt)
            ON CONFLICT (lot_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(Long lotId, String qrPayload, Instant generatedAt);
}
