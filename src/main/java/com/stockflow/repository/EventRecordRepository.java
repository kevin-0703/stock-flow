package com.stockflow.repository;

import com.stockflow.entity.EventRecord;
import com.stockflow.entity.EventStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface EventRecordRepository extends JpaRepository<EventRecord, UUID> {
    List<EventRecord> findByStatusOrderByCreatedAtAscIdAsc(EventStatus status, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from EventRecord e where e.id = :id")
    Optional<EventRecord> lockById(@Param("id") UUID id);
}
