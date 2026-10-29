package com.dyadyastem;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class DyadyaStemApplication {

    public static void main(String[] args) {
        SpringApplication.run(DyadyaStemApplication.class, args);
    }
}
