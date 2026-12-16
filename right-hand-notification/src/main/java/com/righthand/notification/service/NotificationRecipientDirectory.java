package com.righthand.notification.service;

import com.righthand.communal.page.PageResult;
import com.righthand.support.error.ValidationException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class NotificationRecipientDirectory {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_KEYWORD_LENGTH = 100;

    private final JdbcTemplate jdbcTemplate;

    public NotificationRecipientDirectory(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public PageResult<NotificationRecipientView> searchRecipients(
            String keyword, int page, int size) {
        validatePage(page, size);
        String normalizedKeyword = normalizeKeyword(keyword);
        String where = "";
        List<Object> args = new ArrayList<>();
        if (normalizedKeyword != null) {
            where = " where lower(coalesce(username, '')) like ? escape '\\'"
                    + " or lower(coalesce(email, '')) like ? escape '\\'";
            String pattern = "%" + escapeLike(normalizedKeyword.toLowerCase(Locale.ROOT)) + "%";
            args.add(pattern);
            args.add(pattern);
        }
        Long total = jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_user" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((long) page * size);
        List<NotificationRecipientView> items = jdbcTemplate.query(
                "select id, username, email, avatar_url, status from rh_identity_user"
                        + where + " order by id asc limit ? offset ?",
                (resultSet, rowNumber) -> new NotificationRecipientView(
                        resultSet.getLong("id"),
                        resultSet.getString("username"),
                        resultSet.getString("email"),
                        resultSet.getString("avatar_url"),
                        resultSet.getString("status")),
                pageArgs.toArray());
        return new PageResult<>(items, page, size, total == null ? 0 : total);
    }

    public long countActiveUsers() {
        Long count = jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_user where status = 'ACTIVE'", Long.class);
        return count == null ? 0 : count;
    }

    public List<Long> listActiveUserIds() {
        return jdbcTemplate.queryForList(
                "select id from rh_identity_user where status = 'ACTIVE' order by id asc", Long.class);
    }

    public Map<Long, String> findStatuses(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        String placeholders = String.join(",", java.util.Collections.nCopies(userIds.size(), "?"));
        List<java.util.Map.Entry<Long, String>> rows = jdbcTemplate.query(
                "select id, status from rh_identity_user where id in (" + placeholders + ")",
                (resultSet, rowNumber) -> Map.entry(
                        resultSet.getLong("id"), resultSet.getString("status")),
                userIds.toArray());
        Map<Long, String> statuses = new HashMap<>();
        for (Map.Entry<Long, String> row : rows) {
            statuses.put(row.getKey(), row.getValue());
        }
        return statuses;
    }

    private static String normalizeKeyword(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return null;
        }
        String trimmed = keyword.trim();
        if (trimmed.length() > MAX_KEYWORD_LENGTH) {
            throw new ValidationException(
                    "INVALID_KEYWORD", "Keyword must not exceed " + MAX_KEYWORD_LENGTH + " characters.");
        }
        return trimmed;
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
