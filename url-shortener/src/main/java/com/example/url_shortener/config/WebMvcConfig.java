package com.example.url_shortener.config;

import com.example.url_shortener.filter.CorrelationIdFilter;
import com.example.url_shortener.ratelimit.RateLimitInterceptor;
import com.example.url_shortener.security.ApiKeyAuthInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final ApiKeyAuthInterceptor apiKeyAuthInterceptor;

    private final RateLimitInterceptor rateLimitInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry interceptorRegistry) {
        // Authentication must run first so the rate limiter can key its
        // sliding window on the authenticated account instead of the raw IP.
        interceptorRegistry.addInterceptor(apiKeyAuthInterceptor)
                .addPathPatterns("/api/**")
                .order(0);
        interceptorRegistry.addInterceptor(rateLimitInterceptor)
                .addPathPatterns("/api/**")
                .order(1);
    }

    @Bean
    public FilterRegistrationBean<CorrelationIdFilter> correlationIdFilterRegistration(
            CorrelationIdFilter correlationIdFilter) {
        FilterRegistrationBean<CorrelationIdFilter> filterRegistration =
                new FilterRegistrationBean<>(correlationIdFilter);
        filterRegistration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return filterRegistration;
    }
}
