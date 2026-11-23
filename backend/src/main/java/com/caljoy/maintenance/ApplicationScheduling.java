package com.caljoy.maintenance;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "app.maintenance.scheduling-enabled", havingValue = "true", matchIfMissing = true)
public class ApplicationScheduling {
}
