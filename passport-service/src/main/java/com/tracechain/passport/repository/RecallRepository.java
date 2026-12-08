package com.tracechain.passport.repository;

import com.tracechain.passport.model.Recall;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecallRepository extends JpaRepository<Recall, Long> {

    Optional<Recall> findFirstByLotIdOrderByCreatedAtDesc(Long lotId);
}
