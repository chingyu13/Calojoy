package com.caljoy.maintenance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
    "app.maintenance.scheduling-enabled=false", "app.session.jdbc.enabled=false", "caljoy.admin.enabled=false"
})
class MaintenanceJobIntegrationTest {
    @Autowired ApplicationContext context;
    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbc;

    @Test
    void workerRunsMaintenanceWithoutStartingTheWebApplicationOrItsSchedulers() {
        assertTrue(context.getBeansOfType(ScheduledAnnotationBeanPostProcessor.class).isEmpty());
        new ResourceDatabasePopulator(new ClassPathResource("sql/SESSION.sql")).execute(dataSource);
        jdbc.update("DELETE FROM SPRING_SESSION");
        insertSession("expired", System.currentTimeMillis() - 60_000);
        insertSession("current", System.currentTimeMillis() + 60_000);

        MaintenanceJob.DAILY_CLEANUP.run(context);
        MaintenanceJob.WEEKLY_GROUPS.run(context);

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION WHERE SESSION_ID = 'current'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION", Integer.class));
    }

    private void insertSession(String id, long expiresAt) {
        jdbc.update("""
            INSERT INTO SPRING_SESSION
            (PRIMARY_ID, SESSION_ID, CREATION_TIME, LAST_ACCESS_TIME, MAX_INACTIVE_INTERVAL, EXPIRY_TIME)
            VALUES (?, ?, 0, 0, 1800, ?)
            """, id, id, expiresAt);
    }
}
