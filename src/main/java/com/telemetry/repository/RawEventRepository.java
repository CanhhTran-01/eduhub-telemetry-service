package com.telemetry.repository;

import com.telemetry.entity.RawEvent;
import com.telemetry.entity.RawEvent.ProcessStatus;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RawEventRepository extends JpaRepository<RawEvent, String>, JpaSpecificationExecutor<RawEvent> {
    long countByProcessStatus(ProcessStatus status);

    @Query("select distinct event.source from RawEvent event order by event.source")
    List<String> findDistinctSources();

    @Query(
            """
            select event from RawEvent event
            where event.processStatus = :status
              and (event.nextRetryAt is null or event.nextRetryAt <= :now)
            order by event.occurredAt asc
            """)
    List<RawEvent> findReadyForProcessing(
            @Param("status") ProcessStatus status, @Param("now") Instant now, Pageable pageable);
}
