package com.example.url_shortener.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.circuitbreaker.event.CircuitBreakerOnStateTransitionEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
public class Resilience4jConfig {

    @Bean
    public SmartInitializingSingleton circuitBreakerStateTransitionLogger(CircuitBreakerRegistry circuitBreakerRegistry) {
        return () -> circuitBreakerRegistry.getEventPublisher()
                .onEntryAdded(entryAddedEvent -> attachStateTransitionLoggingTo(entryAddedEvent.getAddedEntry()))
                .onEntryReplaced(entryReplacedEvent -> attachStateTransitionLoggingTo(entryReplacedEvent.getNewEntry()));
    }

    private void attachStateTransitionLoggingTo(CircuitBreaker circuitBreaker) {
        circuitBreaker.getEventPublisher().onStateTransition(this::logStateTransition);
    }

    private void logStateTransition(CircuitBreakerOnStateTransitionEvent stateTransitionEvent) {
        log.warn("Circuit breaker [{}] transitioned from [{}] to [{}]",
                stateTransitionEvent.getCircuitBreakerName(),
                stateTransitionEvent.getStateTransition().getFromState(),
                stateTransitionEvent.getStateTransition().getToState());
    }
}
