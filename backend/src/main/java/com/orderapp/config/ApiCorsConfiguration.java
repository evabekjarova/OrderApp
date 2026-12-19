package com.orderapp.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.net.URI;

@Configuration(proxyBeanMethods = false)
public class ApiCorsConfiguration implements WebMvcConfigurer {

    private final String allowedOrigin;

    public ApiCorsConfiguration(@Value("${orderapp.cors.allowed-origin:http://localhost:5173}") String allowedOrigin) {
        URI origin = URI.create(allowedOrigin);
        if (!("http".equals(origin.getScheme()) || "https".equals(origin.getScheme()))
                || origin.getHost() == null || origin.getUserInfo() != null
                || !origin.getPath().isEmpty() || origin.getQuery() != null || origin.getFragment() != null) {
            throw new IllegalArgumentException("orderapp.cors.allowed-origin must be a single HTTP or HTTPS origin.");
        }
        this.allowedOrigin = allowedOrigin;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigin)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders(HttpHeaders.CONTENT_TYPE, HttpHeaders.ACCEPT)
                .exposedHeaders(HttpHeaders.LOCATION);
    }
}
