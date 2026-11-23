package com.caljoy.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.caljoy.dto.AdminStatsResponse;

@Service
public class AdminService {

    private final JdbcTemplate jdbc;

    public AdminService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public AdminStatsResponse stats() {
        LocalDateTime today = LocalDate.now().atStartOfDay();
        LocalDateTime weekAgo = today.minusDays(6);

        Map<String, Long> friendships = new LinkedHashMap<>();
        jdbc.query(
            "SELECT status, COUNT(*) FROM friendships GROUP BY status",
            row -> { friendships.put(row.getString(1), row.getLong(2)); }
        );

        return new AdminStatsResponse(
            count("SELECT COUNT(*) FROM users WHERE is_admin IS NULL"),
            count("SELECT COUNT(*) FROM users WHERE is_admin IS NULL AND name IS NOT NULL"),
            count("""
                SELECT COUNT(DISTINCT user_id) FROM (
                    SELECT user_id FROM food_log WHERE created_at >= ?
                    UNION
                    SELECT user_id FROM activity_log WHERE created_at >= ?
                ) recent
                """, weekAgo, weekAgo),
            count("""
                SELECT COUNT(DISTINCT group_id) FROM current_group
                WHERE week_start_at = (SELECT MAX(week_start_at) FROM current_group)
                """),
            friendships,
            count("SELECT COUNT(*) FROM activity_log WHERE deleted_at IS NULL AND created_at >= ?", today),
            count("SELECT COUNT(*) FROM activity_log WHERE deleted_at IS NULL AND created_at >= ?", weekAgo),
            count("SELECT COUNT(*) FROM food_log WHERE deleted_at IS NULL AND created_at >= ?", today),
            count("SELECT COUNT(*) FROM food_log WHERE deleted_at IS NULL AND created_at >= ?", weekAgo)
        );
    }

    private long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }
}
