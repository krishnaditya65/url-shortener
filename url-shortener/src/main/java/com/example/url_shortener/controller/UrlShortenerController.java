package com.example.url_shortener.controller;

import com.example.url_shortener.exception.MissingApiKeyException;
import com.example.url_shortener.model.dto.BulkCreateUrlsRequest;
import com.example.url_shortener.model.dto.BulkCreateUrlsResponse;
import com.example.url_shortener.model.dto.CreateUrlRequest;
import com.example.url_shortener.model.dto.CreateUrlResponse;
import com.example.url_shortener.model.dto.PreviewResponse;
import com.example.url_shortener.ratelimit.RateLimitInterceptor;
import com.example.url_shortener.security.ApiAuthenticationService;
import com.example.url_shortener.security.AuthenticatedAccount;
import com.example.url_shortener.service.ClickAnalyticsService;
import com.example.url_shortener.service.LinkAccessPolicy;
import com.example.url_shortener.service.UrlShortenerService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequiredArgsConstructor
public class UrlShortenerController {

    private final UrlShortenerService urlShortenerService;

    private final ClickAnalyticsService clickAnalyticsService;

    private final ApiAuthenticationService apiAuthenticationService;

    private final LinkAccessPolicy linkAccessPolicy;

    @Value("${app.security.api-key-header}")
    private String apiKeyHeaderName;

    @PostMapping("/api/urls")
    public ResponseEntity<CreateUrlResponse> createShortUrl(@Valid @RequestBody CreateUrlRequest createUrlRequest,
                                                            HttpServletRequest httpServletRequest) {
        AuthenticatedAccount creatorAccount = AuthenticatedAccount.fromRequest(httpServletRequest);
        String creatorIpAddress = RateLimitInterceptor.extractClientIpAddressFrom(httpServletRequest);
        CreateUrlResponse createUrlResponse =
                urlShortenerService.createShortUrl(createUrlRequest, creatorIpAddress, creatorAccount);
        return ResponseEntity.status(HttpStatus.CREATED)
                .location(URI.create(createUrlResponse.getShortUrl()))
                .body(createUrlResponse);
    }

    @PostMapping("/api/urls/bulk")
    public ResponseEntity<BulkCreateUrlsResponse> createShortUrlsInBulk(
            @Valid @RequestBody BulkCreateUrlsRequest bulkCreateUrlsRequest,
            HttpServletRequest httpServletRequest) {
        AuthenticatedAccount creatorAccount = AuthenticatedAccount.fromRequest(httpServletRequest);
        String creatorIpAddress = RateLimitInterceptor.extractClientIpAddressFrom(httpServletRequest);
        BulkCreateUrlsResponse bulkCreateUrlsResponse = urlShortenerService
                .createShortUrlsInBulk(bulkCreateUrlsRequest, creatorIpAddress, creatorAccount);
        return ResponseEntity.status(HttpStatus.OK).body(bulkCreateUrlsResponse);
    }

    @GetMapping("/{shortCode}")
    public ResponseEntity<Void> redirectToOriginalUrl(@PathVariable String shortCode) {
        String originalLongUrl = urlShortenerService.resolveActiveUrlMapping(shortCode).getLongUrl();
        clickAnalyticsService.recordClick(shortCode);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(originalLongUrl))
                .build();
    }

    /**
     * Returns link metadata without redirecting. PUBLIC links are readable by
     * anyone; PRIVATE links require the owner or an admin to authenticate.
     */
    @GetMapping("/{shortCode}/preview")
    public ResponseEntity<PreviewResponse> previewShortLink(@PathVariable String shortCode,
                                                            HttpServletRequest httpServletRequest) {
        PreviewResponse previewResponse = urlShortenerService.buildPreviewForActiveUrlMapping(shortCode);
        enforcePreviewVisibility(shortCode, httpServletRequest);
        return ResponseEntity.ok(previewResponse);
    }

    private void enforcePreviewVisibility(String shortCode, HttpServletRequest httpServletRequest) {
        if (!urlShortenerService.isPrivateUrlMapping(shortCode)) {
            return;
        }
        String presentedApiKey = httpServletRequest.getHeader(apiKeyHeaderName);
        if (presentedApiKey == null || presentedApiKey.isBlank()) {
            throw new MissingApiKeyException();
        }
        AuthenticatedAccount authenticatedAccount =
                apiAuthenticationService.resolveAccountByApiKey(presentedApiKey);
        linkAccessPolicy.assertCallerCanManageUrlMapping(
                urlShortenerService.getUrlMappingByShortCode(shortCode), authenticatedAccount);
    }
}
