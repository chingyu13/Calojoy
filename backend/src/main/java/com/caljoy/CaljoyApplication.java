package com.caljoy;

import java.time.Instant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

import com.caljoy.config.FoodAiProperties;
import com.caljoy.maintenance.MaintenanceJob;

@SpringBootApplication
// Register FoodAiProperties as a Spring bean so FoodAiService can inject it.
@EnableConfigurationProperties(FoodAiProperties.class)
public class CaljoyApplication {

	public static void main(String[] args) {
		if (args.length > 0 && args[0].startsWith("--maintenance-job=")) {
			MaintenanceJob job = MaintenanceJob.named(args[0].substring("--maintenance-job=".length()));
			if (job.isDue(Instant.now())) {
				try (var context = new SpringApplicationBuilder(CaljoyApplication.class)
						.web(WebApplicationType.NONE)
						.run("--app.maintenance.scheduling-enabled=false", "--app.session.jdbc.enabled=false",
							"--app.demo-seed=off", "--caljoy.admin.enabled=false", "--spring.jpa.hibernate.ddl-auto=none")) {
					job.run(context);
				}
			}
			return;
		}
		SpringApplication.run(CaljoyApplication.class, args);
	}

	// Spring Boot 4 no longer auto-provides RestClient.Builder from the webmvc starter.
	@Bean
	@ConditionalOnMissingBean
	RestClient.Builder restClientBuilder() {
		return RestClient.builder();
	}

}
