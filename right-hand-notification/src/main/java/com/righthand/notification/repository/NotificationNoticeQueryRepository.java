package com.righthand.notification.repository;

import com.righthand.notification.entity.NotificationNoticeEntity;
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
public class NotificationNoticeQueryRepository {
    @PersistenceContext
    private EntityManager entityManager;

    @Transactional(readOnly = true)
    public Page<NotificationNoticeEntity> searchMgt(
            String status, String category, String keyword, Pageable pageable) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<NotificationNoticeEntity> query =
                criteriaBuilder.createQuery(NotificationNoticeEntity.class);
        Root<NotificationNoticeEntity> root = query.from(NotificationNoticeEntity.class);
        query.select(root)
                .where(mgtPredicates(criteriaBuilder, root, status, category, keyword))
                .orderBy(
                        criteriaBuilder.desc(root.get("updatedAt")),
                        criteriaBuilder.desc(root.get("id")));
        List<NotificationNoticeEntity> content = entityManager.createQuery(query)
                .setFirstResult(Math.toIntExact(pageable.getOffset()))
                .setMaxResults(pageable.getPageSize())
                .getResultList();
        CriteriaQuery<Long> countQuery = criteriaBuilder.createQuery(Long.class);
        Root<NotificationNoticeEntity> countRoot = countQuery.from(NotificationNoticeEntity.class);
        countQuery.select(criteriaBuilder.count(countRoot))
                .where(mgtPredicates(criteriaBuilder, countRoot, status, category, keyword));
        long total = entityManager.createQuery(countQuery).getSingleResult();
        return new PageImpl<>(content, pageable, total);
    }

    @Transactional(readOnly = true)
    public Page<NotificationNoticeEntity> searchVisible(
            String category, String keyword, Instant now, Pageable pageable) {
        CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
        CriteriaQuery<NotificationNoticeEntity> query =
                criteriaBuilder.createQuery(NotificationNoticeEntity.class);
        Root<NotificationNoticeEntity> root = query.from(NotificationNoticeEntity.class);
        query.select(root)
                .where(visiblePredicates(criteriaBuilder, root, category, keyword, now))
                .orderBy(
                        criteriaBuilder.desc(root.get("pinned")),
                        criteriaBuilder.asc(root.get("sortOrder")),
                        criteriaBuilder.desc(root.get("id")));
        List<NotificationNoticeEntity> content = entityManager.createQuery(query)
                .setFirstResult(Math.toIntExact(pageable.getOffset()))
                .setMaxResults(pageable.getPageSize())
                .getResultList();
        CriteriaQuery<Long> countQuery = criteriaBuilder.createQuery(Long.class);
        Root<NotificationNoticeEntity> countRoot = countQuery.from(NotificationNoticeEntity.class);
        countQuery.select(criteriaBuilder.count(countRoot))
                .where(visiblePredicates(criteriaBuilder, countRoot, category, keyword, now));
        long total = entityManager.createQuery(countQuery).getSingleResult();
        return new PageImpl<>(content, pageable, total);
    }

    private static Predicate[] mgtPredicates(
            CriteriaBuilder criteriaBuilder,
            Root<NotificationNoticeEntity> root,
            String status,
            String category,
            String keyword) {
        List<Predicate> predicates = new ArrayList<>();
        if (status != null) {
            predicates.add(criteriaBuilder.equal(root.get("status"), status));
        }
        if (category != null) {
            predicates.add(criteriaBuilder.equal(root.get("category"), category));
        }
        addKeywordPredicate(criteriaBuilder, root, keyword, predicates);
        return predicates.toArray(Predicate[]::new);
    }

    private static Predicate[] visiblePredicates(
            CriteriaBuilder criteriaBuilder,
            Root<NotificationNoticeEntity> root,
            String category,
            String keyword,
            Instant now) {
        List<Predicate> predicates = new ArrayList<>();
        predicates.add(criteriaBuilder.equal(root.get("status"), NotificationNoticeEntity.STATUS_PUBLISHED));
        predicates.add(criteriaBuilder.or(
                criteriaBuilder.isNull(root.get("publishedAt")),
                criteriaBuilder.lessThanOrEqualTo(root.get("publishedAt"), now)));
        predicates.add(criteriaBuilder.or(
                criteriaBuilder.isNull(root.get("startsAt")),
                criteriaBuilder.lessThanOrEqualTo(root.get("startsAt"), now)));
        predicates.add(criteriaBuilder.or(
                criteriaBuilder.isNull(root.get("endsAt")),
                criteriaBuilder.greaterThan(root.get("endsAt"), now)));
        if (category != null) {
            predicates.add(criteriaBuilder.equal(root.get("category"), category));
        }
        addKeywordPredicate(criteriaBuilder, root, keyword, predicates);
        return predicates.toArray(Predicate[]::new);
    }

    private static void addKeywordPredicate(
            CriteriaBuilder criteriaBuilder,
            Root<NotificationNoticeEntity> root,
            String keyword,
            List<Predicate> predicates) {
        if (keyword == null) {
            return;
        }
        String pattern = "%" + NotificationCampaignQueryRepository.escapeLike(
                keyword.toLowerCase(Locale.ROOT)) + "%";
        predicates.add(criteriaBuilder.or(
                criteriaBuilder.like(criteriaBuilder.lower(root.get("title")), pattern, '\\'),
                criteriaBuilder.like(criteriaBuilder.lower(root.get("summary")), pattern, '\\')));
    }
}
