package com.gearbound.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class GearboundApplication {

    public static void main(String[] args) {
        SpringApplication.run(GearboundApplication.class, args);
    }
}
