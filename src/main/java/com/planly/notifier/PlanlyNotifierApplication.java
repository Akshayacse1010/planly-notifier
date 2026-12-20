package com.planly.notifier;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

@SpringBootApplication
@ConfigurationPropertiesScan
public class PlanlyNotifierApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(PlanlyNotifierApplication.class, args);
        Environment env = context.getEnvironment();
        if (env.matchesProfiles("cron")
                && env.getProperty("spring.main.web-application-type", WebApplicationType.class) == WebApplicationType.NONE) {
            int exitCode = SpringApplication.exit(context);
            System.exit(exitCode);
        }
    }
}
