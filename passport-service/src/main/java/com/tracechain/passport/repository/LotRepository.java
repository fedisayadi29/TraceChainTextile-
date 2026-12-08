package com.tracechain.passport.repository;

import com.tracechain.passport.model.Lot;
import com.tracechain.passport.model.LotStatus;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LotRepository extends JpaRepository<Lot, Long> {

    boolean existsByLotCode(String lotCode);

    boolean existsByProductId(Long productId);

    Page<Lot> findByStatus(LotStatus status, Pageable pageable);

    Optional<Lot> findByLotCode(String lotCode);
}
