package com.example.url_shortener.ratelimit;

import com.example.url_shortener.exception.RateLimitExceededException;
import com.example.url_shortener.security.AuthenticatedAccount;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@RequiredArgsConstructor
public class RateLimitInterceptor implements HandlerInterceptor {

    private static final String X_FORWARDED_FOR_HEADER = "X-Forwarded-For";

    private static final String ACCOUNT_IDENTIFIER_PREFIX = "account:";

    private static final String IP_IDENTIFIER_PREFIX = "ip:";

    private final RateLimitService rateLimitService;

    @Override
    public boolean preHandle(HttpServletRequest httpServletRequest,
                             HttpServletResponse httpServletResponse,
                             Object handler) {
        String clientIdentifier = resolveClientIdentifier(httpServletRequest);
        if (!rateLimitService.allowRequest(clientIdentifier)) {
            throw new RateLimitExceededException(clientIdentifier, rateLimitService.getMaxRequestsPerMinuteAllowed());
        }
        return true;
    }

    /**
     * Authenticated callers are limited per account (one noisy key cannot be
     * spread across many IPs); unauthenticated callers fall back to per-IP.
     */
    private String resolveClientIdentifier(HttpServletRequest httpServletRequest) {
        Object authenticatedAccountAttribute = httpServletRequest.getAttribute(AuthenticatedAccount.REQUEST_ATTRIBUTE_KEY);
        if (authenticatedAccountAttribute instanceof AuthenticatedAccount authenticatedAccount) {
            return ACCOUNT_IDENTIFIER_PREFIX + authenticatedAccount.accountId();
        }
        return IP_IDENTIFIER_PREFIX + extractClientIpAddressFrom(httpServletRequest);
    }

    public static String extractClientIpAddressFrom(HttpServletRequest httpServletRequest) {
        String forwardedForHeader = httpServletRequest.getHeader(X_FORWARDED_FOR_HEADER);
        if (forwardedForHeader != null && !forwardedForHeader.isBlank()) {
            return forwardedForHeader.split(",")[0].trim();
        }
        return httpServletRequest.getRemoteAddr();
    }
}
