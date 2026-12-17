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
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AuditLogExportRepository {
    @PersistenceContext
    private EntityManager entityManager;

    @Transactional(readOnly = true)
    public List<AuditLogEntity> findBatch(
            AuditLogFilter filter,
            Instant cursorOccurredAt,
            Long cursorId,
            int limit) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<AuditLogEntity> criteriaQuery = criteriaBuilder.createQuery(AuditLogEntity.class);
        Root<AuditLogEntity> root = criteriaQuery.from(AuditLogEntity.class);
        List<Predicate> predicates = new ArrayList<>(
                AuditLogQueryRepository.searchPredicates(criteriaBuilder, root, filter));
        AuditLogQueryRepository.addCursorPredicate(
                criteriaBuilder, root, predicates, cursorOccurredAt, cursorId);
        criteriaQuery
                .select(root)
                .where(predicates.toArray(Predicate[]::new))
                .orderBy(
                        criteriaBuilder.desc(root.get("occurredAt")),
                        criteriaBuilder.desc(root.get("id")));
        return entityManager.createQuery(criteriaQuery).setMaxResults(limit).getResultList();
    }
}
