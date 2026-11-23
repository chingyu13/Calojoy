package com.caljoy.e2e;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verifyNoInteractions;
import java.sql.Connection;
import java.util.Arrays;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.caljoy.service.CompetitionService;
import com.caljoy.service.FoodAiService;
import com.caljoy.support.SchedulerIsolation;
import com.caljoy.support.SchedulerIsolation.InertScheduler;

@SpringBootTest
@Import(SchedulerIsolation.class)
class TestEnvironmentSafetyTest {
    @Autowired ApplicationContext context;
    @Autowired Environment environment;
    @Autowired DataSource datasource;
    @Autowired InertScheduler scheduler;
    @Autowired ScheduledAnnotationBeanPostProcessor scheduledProcessor;
    @MockitoBean(enforceOverride = true) FoodAiService foodAiService;
    @MockitoBean(enforceOverride = true) CompetitionService competitionService;

    @Test void thisSpringContextRegistersCronWithInertSchedulerAndUsesMemoryDatabase() throws Exception {
        assertEquals(1, context.getBeansOfType(TaskScheduler.class).size());
        assertSame(scheduler, context.getBean(TaskScheduler.class));
        // Weekly competition groups and the daily invitation photo cleanup
        assertEquals(2, scheduledProcessor.getScheduledTasks().size());
        assertEquals(
            java.util.Set.of("0 0 0 * * MON", "0 0 3 * * *"),
            scheduler.registeredTriggers().stream()
                .map(trigger -> assertInstanceOf(CronTrigger.class, trigger).getExpression())
                .collect(java.util.stream.Collectors.toSet()));
        assertTrue(Arrays.asList(environment.getActiveProfiles()).contains("test"));
        assertEquals("never", environment.getProperty("spring.sql.init.mode"));
        assertEquals("create-drop", environment.getProperty("spring.jpa.hibernate.ddl-auto"));
        assertEquals("", environment.getProperty("app.food-ai.gemini-api-key"));
        try (Connection connection = datasource.getConnection()) {
            assertEquals("jdbc:h2:mem:caljoy_tests", connection.getMetaData().getURL());
            assertEquals("H2", connection.getMetaData().getDatabaseProductName());
        }
        verifyNoInteractions(foodAiService, competitionService);
    }
}
