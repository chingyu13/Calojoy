package com.caljoy.support;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledFuture;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import static org.mockito.Mockito.mock;

/**
 * Routes Spring scheduled tasks in contexts importing this configuration to an inert
 * scheduler with no executor or retained Runnable. Direct synchronous service calls
 * still exercise real business logic. This does not disable arbitrary threads or
 * scheduling in contexts that do not import this configuration.
 */
@TestConfiguration(proxyBeanMethods = false)
public class SchedulerIsolation {
    @Bean
    public InertScheduler taskScheduler() { return new InertScheduler(); }

    @Bean
    SchedulingConfigurer isolatedScheduling(InertScheduler scheduler) {
        return registrar -> registrar.setTaskScheduler(scheduler);
    }

    public static final class InertScheduler implements TaskScheduler {
        private final List<Trigger> triggers = new ArrayList<>();

        public List<Trigger> registeredTriggers() { return List.copyOf(triggers); }

        @Override
        public ScheduledFuture<?> schedule(Runnable task, Trigger trigger) {
            triggers.add(trigger);
            // Deliberately do not retain or run the task, even if its due time is past.
            return mock(ScheduledFuture.class);
        }

        @Override public ScheduledFuture<?> schedule(Runnable task, Instant start) {
            throw new AssertionError("Unexpected one-shot task in isolated tests");
        }
        @Override public ScheduledFuture<?> scheduleAtFixedRate(Runnable task, Instant start, Duration period) {
            throw new AssertionError("Unexpected fixed-rate task in isolated tests");
        }
        @Override public ScheduledFuture<?> scheduleAtFixedRate(Runnable task, Duration period) {
            throw new AssertionError("Unexpected fixed-rate task in isolated tests");
        }
        @Override public ScheduledFuture<?> scheduleWithFixedDelay(Runnable task, Instant start, Duration delay) {
            throw new AssertionError("Unexpected fixed-delay task in isolated tests");
        }
        @Override public ScheduledFuture<?> scheduleWithFixedDelay(Runnable task, Duration delay) {
            throw new AssertionError("Unexpected fixed-delay task in isolated tests");
        }
    }
}
