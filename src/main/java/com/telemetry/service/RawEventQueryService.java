package com.telemetry.service;

import com.telemetry.dto.PageResponse;
import com.telemetry.dto.RawEventDetailResponse;
import com.telemetry.dto.RawEventResponse;
import com.telemetry.dto.RawEventStatsResponse;
import com.telemetry.entity.RawEvent;
import com.telemetry.entity.RawEvent.ProcessStatus;
import com.telemetry.exception.AppException;
import com.telemetry.exception.ErrorCode;
import com.telemetry.repository.RawEventRepository;
import com.telemetry.specification.RawEventSpecification;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RawEventQueryService {
    private final RawEventRepository repository;
    private final RawEventUpdateStream updateStream;

    @Transactional(readOnly = true)
    public PageResponse<RawEventResponse> search(
            ProcessStatus status, String source, String query, int page, int size) {
        Page<RawEvent> events = repository.findAll(
                RawEventSpecification.search(status, blankToNull(source), blankToNull(query)),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt")));
        return PageResponse.from(events.map(RawEventResponse::from));
    }

    @Transactional(readOnly = true)
    public RawEventStatsResponse stats() {
        return new RawEventStatsResponse(
                repository.count(),
                repository.countByProcessStatus(ProcessStatus.PROCESSED),
                repository.countByProcessStatus(ProcessStatus.PENDING),
                repository.countByProcessStatus(ProcessStatus.FAILED),
                repository.countByProcessStatus(ProcessStatus.SKIPPED));
    }

    @Transactional(readOnly = true)
    public List<String> sources() {
        return repository.findDistinctSources();
    }

    @Transactional(readOnly = true)
    public RawEventDetailResponse get(String eventId) {
        return RawEventDetailResponse.from(findEvent(eventId));
    }

    @Transactional
    public RawEventResponse retry(String eventId) {
        RawEvent event = findEvent(eventId);
        if (event.getProcessStatus() != ProcessStatus.FAILED) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    List.of(new AppException.FieldError("processStatus", "Chỉ có thể xử lý lại event FAILED")));
        }
        event.setProcessStatus(ProcessStatus.PENDING);
        event.setRetryCount(0);
        event.setProcessError(null);
        event.setProcessedAt(null);
        event.setNextRetryAt(null);
        updateStream.publishAfterCommit(event);
        return RawEventResponse.from(event);
    }

    private RawEvent findEvent(String eventId) {
        return repository.findById(eventId).orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
