package com.tracechain.trace.repository;

import com.tracechain.trace.model.TraceEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TraceEventRepository extends JpaRepository<TraceEvent, UUID> {

    List<TraceEvent> findByLotIdOrderBySequenceAsc(String lotId);

    List<TraceEvent> findByLotIdAndSequenceGreaterThanEqualOrderBySequenceAsc(String lotId, long fromSequence);
}
