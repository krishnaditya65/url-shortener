package com.example.url_shortener.exception;

import com.example.url_shortener.model.dto.ErrorResponse;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(InvalidUrlException.class)
    public ResponseEntity<ErrorResponse> handleInvalidUrl(InvalidUrlException invalidUrlException,
                                                          HttpServletRequest httpServletRequest) {
        return buildErrorResponse(HttpStatus.BAD_REQUEST, invalidUrlException.getMessage(), httpServletRequest);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationFailure(MethodArgumentNotValidException validationException,
                                                                 HttpServletRequest httpServletRequest) {
        String joinedFieldErrors = validationException.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> fieldError.getField() + ": " + fieldError.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return buildErrorResponse(HttpStatus.BAD_REQUEST, joinedFieldErrors, httpServletRequest);
    }

    @ExceptionHandler(UrlNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleUrlNotFound(UrlNotFoundException urlNotFoundException,
                                                           HttpServletRequest httpServletRequest) {
        return buildErrorResponse(HttpStatus.NOT_FOUND, urlNotFoundException.getMessage(), httpServletRequest);
    }

    @ExceptionHandler(AliasAlreadyExistsException.class)
    public ResponseEntity<ErrorResponse> handleAliasAlreadyExists(AliasAlreadyExistsException aliasException,
                                                                  HttpServletRequest httpServletRequest) {
        return buildErrorResponse(HttpStatus.CONFLICT, aliasException.getMessage(), httpServletRequest);
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ErrorResponse> handleRateLimitExceeded(RateLimitExceededException rateLimitException,
                                                                 HttpServletRequest httpServletRequest) {
        ErrorResponse errorResponse = ErrorResponse.builder()
                .status(HttpStatus.TOO_MANY_REQUESTS.value())
                .error(HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase())
                .message(rateLimitException.getMessage())
                .path(httpServletRequest.getRequestURI())
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header("Retry-After", "60")
                .body(errorResponse);
    }

    @ExceptionHandler(ShortCodeGenerationException.class)
    public ResponseEntity<ErrorResponse> handleShortCodeGeneration(ShortCodeGenerationException generationException,
                                                                   HttpServletRequest httpServletRequest) {
        log.error("Short code generation failed", generationException);
        return buildErrorResponse(HttpStatus.SERVICE_UNAVAILABLE, generationException.getMessage(), httpServletRequest);
    }

    @ExceptionHandler({MissingApiKeyException.class, InvalidApiKeyException.class})
    public ResponseEntity<ErrorResponse> handleApiKeyFailures(RuntimeException apiKeyException,
                                                              HttpServletRequest httpServletRequest) {
        return buildErrorResponse(HttpStatus.UNAUTHORIZED, apiKeyException.getMessage(), httpServletRequest);
    }

    @ExceptionHandler(ForbiddenOperationException.class)
    public ResponseEntity<ErrorResponse> handleForbiddenOperation(ForbiddenOperationException forbiddenException,
                                                                  HttpServletRequest httpServletRequest) {
        return buildErrorResponse(HttpStatus.FORBIDDEN, forbiddenException.getMessage(), httpServletRequest);
    }

    @ExceptionHandler(LinkDisabledException.class)
    public ResponseEntity<ErrorResponse> handleLinkDisabled(LinkDisabledException linkDisabledException,
                                                            HttpServletRequest httpServletRequest) {
        return buildErrorResponse(HttpStatus.GONE, linkDisabledException.getMessage(), httpServletRequest);
    }

    @ExceptionHandler(AccountAlreadyExistsException.class)
    public ResponseEntity<ErrorResponse> handleAccountAlreadyExists(AccountAlreadyExistsException accountException,
                                                                    HttpServletRequest httpServletRequest) {
        return buildErrorResponse(HttpStatus.CONFLICT, accountException.getMessage(), httpServletRequest);
    }

    @ExceptionHandler(BulkLimitExceededException.class)
    public ResponseEntity<ErrorResponse> handleBulkLimitExceeded(BulkLimitExceededException bulkLimitException,
                                                                 HttpServletRequest httpServletRequest) {
        return buildErrorResponse(HttpStatus.BAD_REQUEST, bulkLimitException.getMessage(), httpServletRequest);
    }

    @ExceptionHandler(CallNotPermittedException.class)
    public ResponseEntity<ErrorResponse> handleCircuitBreakerOpen(CallNotPermittedException circuitOpenException,
                                                                  HttpServletRequest httpServletRequest) {
        log.error("Circuit breaker open; a dependent system is unavailable", circuitOpenException);
        return buildErrorResponse(
                HttpStatus.SERVICE_UNAVAILABLE,
                "A dependent system is temporarily unavailable; please retry shortly",
                httpServletRequest);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception unexpectedException,
                                                          HttpServletRequest httpServletRequest) {
        log.error("Unexpected error while handling request", unexpectedException);
        return buildErrorResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected internal error occurred",
                httpServletRequest);
    }

    private ResponseEntity<ErrorResponse> buildErrorResponse(HttpStatus httpStatus,
                                                             String message,
                                                             HttpServletRequest httpServletRequest) {
        ErrorResponse errorResponse = ErrorResponse.builder()
                .status(httpStatus.value())
                .error(httpStatus.getReasonPhrase())
                .message(message)
                .path(httpServletRequest.getRequestURI())
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(httpStatus).body(errorResponse);
    }
}
