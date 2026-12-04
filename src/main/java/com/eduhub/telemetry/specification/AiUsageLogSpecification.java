package com.eduhub.telemetry.specification;

import com.eduhub.telemetry.entity.AiUsageLog;
import com.eduhub.telemetry.entity.AiUsageLog.Status;
import com.eduhub.telemetry.entity.AiUsageLog.Source;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

@NoArgsConstructor
public final class AiUsageLogSpecification {

    public static Specification<AiUsageLog> search(
            Instant from, Instant to, String userId, String feature, String model, Source source, Status status) {
        return (root, query, criteriaBuilder) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            if (from != null) predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("occurredAt"), from));
            if (to != null) predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("occurredAt"), to));
            addEqualPredicate(predicates, criteriaBuilder, root.get("userId"), userId);
            addEqualPredicate(predicates, criteriaBuilder, root.get("feature"), feature);
            addEqualPredicate(predicates, criteriaBuilder, root.get("model"), model);
            addEqualPredicate(
                    predicates, criteriaBuilder, root.get("source"), source == null ? null : source.name());
            if (status != null) predicates.add(criteriaBuilder.equal(root.get("status"), status));
            return criteriaBuilder.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }

    public static Specification<AiUsageLog> errors(
            Instant from, Instant to, String userId, String feature, String model, Source source) {
        return search(from, to, userId, feature, model, source, null)
                .and((root, query, criteriaBuilder) -> root.get("status").in(Status.ERROR, Status.TIMEOUT));
    }

    private static void addEqualPredicate(
            List<jakarta.persistence.criteria.Predicate> predicates,
            jakarta.persistence.criteria.CriteriaBuilder criteriaBuilder,
            jakarta.persistence.criteria.Path<String> path,
            String value) {
        if (value != null && !value.isBlank()) predicates.add(criteriaBuilder.equal(path, value.trim()));
    }
}
