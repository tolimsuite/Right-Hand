package com.righthand.notification.repository;

import com.righthand.notification.entity.NotificationCampaignEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class NotificationCampaignQueryRepository {
    @PersistenceContext
    private EntityManager entityManager;

    @Transactional(readOnly = true)
    public Page<NotificationCampaignEntity> search(String status, String keyword, Pageable pageable) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<NotificationCampaignEntity> query =
                criteriaBuilder.createQuery(NotificationCampaignEntity.class);
        Root<NotificationCampaignEntity> root = query.from(NotificationCampaignEntity.class);
        query.select(root)
                .where(predicates(criteriaBuilder, root, status, keyword))
                .orderBy(
                        criteriaBuilder.desc(root.get("updatedAt")),
                        criteriaBuilder.desc(root.get("id")));
        List<NotificationCampaignEntity> content = entityManager.createQuery(query)
                .setFirstResult(Math.toIntExact(pageable.getOffset()))
                .setMaxResults(pageable.getPageSize())
                .getResultList();
        CriteriaQuery<Long> countQuery = criteriaBuilder.createQuery(Long.class);
        Root<NotificationCampaignEntity> countRoot = countQuery.from(NotificationCampaignEntity.class);
        countQuery.select(criteriaBuilder.count(countRoot))
                .where(predicates(criteriaBuilder, countRoot, status, keyword));
        long total = entityManager.createQuery(countQuery).getSingleResult();
        return new PageImpl<>(content, pageable, total);
    }

    private static Predicate[] predicates(
            CriteriaBuilder criteriaBuilder,
            Root<NotificationCampaignEntity> root,
            String status,
            String keyword) {
        List<Predicate> predicates = new ArrayList<>();
        if (status != null) {
            predicates.add(criteriaBuilder.equal(root.get("status"), status));
        }
        if (keyword != null) {
            String pattern = "%" + escapeLike(keyword.toLowerCase(Locale.ROOT)) + "%";
            predicates.add(criteriaBuilder.like(
                    criteriaBuilder.lower(root.get("title")), pattern, '\\'));
        }
        return predicates.toArray(Predicate[]::new);
    }

    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
