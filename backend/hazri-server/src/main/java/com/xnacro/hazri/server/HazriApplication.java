package com.xnacro.hazri.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point for the Hazri Spring Boot backend server.
 */
@SpringBootApplication
@EnableScheduling
public class HazriApplication {

    public static void main(String[] args) {
        SpringApplication.run(HazriApplication.class, args);
    }
}
