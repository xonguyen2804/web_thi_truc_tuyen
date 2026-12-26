package com.onlineexam.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.onlineexam.service.AuthService;

@Configuration(proxyBeanMethods = false)
public class OnlineExamMvcConfiguration {

    @Bean
    public AuthService authService() {
        return new AuthService();
    }
}