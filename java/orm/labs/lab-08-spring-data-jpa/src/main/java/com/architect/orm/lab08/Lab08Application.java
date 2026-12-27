package com.architect.orm.lab08;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@SpringBootApplication
@EnableJpaAuditing
public class Lab08Application {

    public static void main(String[] args) {
        SpringApplication.run(Lab08Application.class, args);
    }
}
