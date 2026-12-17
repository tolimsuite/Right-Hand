package com.righthand.audit.repository;

import com.righthand.audit.entity.AuditLogEntity;
import com.righthand.audit.service.AuditLogFilter;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AuditLogQueryRepository {
    @PersistenceContext
    private EntityManager entityManager;

    @Transactional(readOnly = true)
    public Page<AuditLogEntity> search(AuditLogFilter filter, Pageable pageable) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<AuditLogEntity> query = criteriaBuilder.createQuery(AuditLogEntity.class);
        Root<AuditLogEntity> root = query.from(AuditLogEntity.class);
        query.select(root)
                .where(searchPredicates(criteriaBuilder, root, filter).toArray(Predicate[]::new))
                .orderBy(
                        criteriaBuilder.desc(root.get("occurredAt")),
                        criteriaBuilder.desc(root.get("id")));
        List<AuditLogEntity> content = entityManager.createQuery(query)
                .setFirstResult(Math.toIntExact(pageable.getOffset()))
                .setMaxResults(pageable.getPageSize())
                .getResultList();
        CriteriaQuery<Long> countQuery = criteriaBuilder.createQuery(Long.class);
        Root<AuditLogEntity> countRoot = countQuery.from(AuditLogEntity.class);
        countQuery.select(criteriaBuilder.count(countRoot))
                .where(searchPredicates(criteriaBuilder, countRoot, filter).toArray(Predicate[]::new));
        long total = entityManager.createQuery(countQuery).getSingleResult();
        return new PageImpl<>(content, pageable, total);
    }

    static List<Predicate> searchPredicates(
            CriteriaBuilder criteriaBuilder, Root<AuditLogEntity> root, AuditLogFilter filter) {
        List<Predicate> predicates = new ArrayList<>();
        if (filter.actorUserId() != null) {
            predicates.add(criteriaBuilder.equal(root.get("actorUserId"), filter.actorUserId()));
        }
        if (filter.action() != null) {
            predicates.add(criteriaBuilder.equal(root.get("action"), filter.action()));
        }
        if (filter.outcome() != null) {
            predicates.add(criteriaBuilder.equal(root.get("outcome"), filter.outcome()));
        }
        if (filter.httpMethod() != null) {
            predicates.add(criteriaBuilder.equal(root.get("httpMethod"), filter.httpMethod()));
        }
        if (filter.statusCode() != null) {
            predicates.add(criteriaBuilder.equal(root.get("statusCode"), filter.statusCode()));
        }
        if (filter.traceId() != null) {
            predicates.add(criteriaBuilder.equal(root.get("traceId"), filter.traceId()));
        }
        if (filter.pathContains() != null) {
            String pattern = "%" + escapeLike(filter.pathContains().toLowerCase(Locale.ROOT)) + "%";
            predicates.add(criteriaBuilder.like(
                    criteriaBuilder.lower(root.get("path")), pattern, '\\'));
        }
        if (filter.from() != null) {
            predicates.add(criteriaBuilder.greaterThanOrEqualTo(
                    root.get("occurredAt"), filter.from()));
        }
        if (filter.to() != null) {
            predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("occurredAt"), filter.to()));
        }
        return predicates;
    }

    static void addCursorPredicate(
            CriteriaBuilder criteriaBuilder,
            Root<AuditLogEntity> root,
            List<Predicate> predicates,
            Instant cursorOccurredAt,
            Long cursorId) {
        if (cursorOccurredAt == null) {
            return;
        }
        predicates.add(criteriaBuilder.or(
                criteriaBuilder.lessThan(root.get("occurredAt"), cursorOccurredAt),
                criteriaBuilder.and(
                        criteriaBuilder.equal(root.get("occurredAt"), cursorOccurredAt),
                        criteriaBuilder.lessThan(root.get("id"), cursorId))));
    }

    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
