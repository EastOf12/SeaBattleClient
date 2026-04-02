package ru.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;

import java.util.Scanner;

@Configuration
public class AppConfig {

    @Bean
    @Scope("singleton")
    public Scanner scanner() {
        return new Scanner(System.in);
    }
}
