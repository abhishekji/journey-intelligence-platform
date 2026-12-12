package com.acme.journey;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
/**
 * Modular monolith: each sub-package (ingestion, analytics, observability, sync) owns its web,
 * service and repository layers and shares only {@code common}, so a module can later be
 * extracted into its own service.
 */
@SpringBootApplication
@EnableScheduling
public class JourneyApplication {
 public static void main(String[] args){SpringApplication.run(JourneyApplication.class,args);}
}
