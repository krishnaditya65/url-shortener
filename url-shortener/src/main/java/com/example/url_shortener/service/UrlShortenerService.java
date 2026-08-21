package com.example.url_shortener.service;

import com.example.url_shortener.exception.AliasAlreadyExistsException;
import com.example.url_shortener.exception.BulkLimitExceededException;
import com.example.url_shortener.exception.InvalidUrlException;
import com.example.url_shortener.exception.LinkDisabledException;
import com.example.url_shortener.exception.UrlNotFoundException;
import com.example.url_shortener.model.LinkVisibility;
import com.example.url_shortener.model.UrlByLongUrl;
import com.example.url_shortener.model.UrlMapping;
import com.example.url_shortener.model.UrlMappingStatus;
import com.example.url_shortener.model.dto.BulkCreateUrlItemResult;
import com.example.url_shortener.model.dto.BulkCreateUrlsRequest;
import com.example.url_shortener.model.dto.BulkCreateUrlsResponse;
import com.example.url_shortener.model.dto.CreateUrlRequest;
import com.example.url_shortener.model.dto.CreateUrlResponse;
import com.example.url_shortener.model.dto.PatchUrlRequest;
import com.example.url_shortener.model.dto.PreviewResponse;
import com.example.url_shortener.repository.ClickCountByDayRepository;
import com.example.url_shortener.repository.UrlByLongUrlRepository;
import com.example.url_shortener.repository.UrlMappingRepository;
import com.example.url_shortener.security.AuthenticatedAccount;
import com.example.url_shortener.util.UrlValidator;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Slf4j
@RequiredArgsConstructor
@Service
public class UrlShortenerService {

    private static final int MAXIMUM_SHORT_CODE_COLLISION_RETRIES = 3;

    private final UrlMappingRepository urlMappingRepository;

    private final UrlByLongUrlRepository urlByLongUrlRepository;

    private final ClickCountByDayRepository clickCountByDayRepository;

    private final ShortCodeCounterService shortCodeCounterService;

    private final CacheService cacheService;

    private final LinkAccessPolicy linkAccessPolicy;

    private final MeterRegistry meterRegistry;

    @Value("${app.short-url.base-url}")
    private String shortUrlBaseUrl;

    @Value("${app.url-management.max-bulk-items}")
    private int maximumBulkItems;

    @CircuitBreaker(name = "cassandraDatabase")
    public CreateUrlResponse createShortUrl(CreateUrlRequest createUrlRequest,
                                            String creatorIpAddress,
                                            AuthenticatedAccount creatorAccount) {
        CreationOutcome creationOutcome = createOrReturnExisting(createUrlRequest, creatorIpAddress, creatorAccount);
        return creationOutcome.createUrlResponse();
    }

    @CircuitBreaker(name = "cassandraDatabase")
    public BulkCreateUrlsResponse createShortUrlsInBulk(BulkCreateUrlsRequest bulkCreateUrlsRequest,
                                                        String creatorIpAddress,
                                                        AuthenticatedAccount creatorAccount) {
        int requestedItemCount = bulkCreateUrlsRequest.getItems().size();
        if (requestedItemCount > maximumBulkItems) {
            throw new BulkLimitExceededException(requestedItemCount, maximumBulkItems);
        }

        List<BulkCreateUrlItemResult> perItemResults = new ArrayList<>(requestedItemCount);
        int createdCount = 0;
        int duplicateCount = 0;
        int failedCount = 0;

        for (CreateUrlRequest itemCreateRequest : bulkCreateUrlsRequest.getItems()) {
            try {
                CreationOutcome itemOutcome =
                        createOrReturnExisting(itemCreateRequest, creatorIpAddress, creatorAccount);
                perItemResults.add(BulkCreateUrlItemResult.builder()
                        .requestedLongUrl(itemCreateRequest.getLongUrl())
                        .outcome(itemOutcome.wasDuplicate()
                                ? BulkCreateUrlItemResult.OUTCOME_DUPLICATE
                                : BulkCreateUrlItemResult.OUTCOME_CREATED)
                        .shortCode(itemOutcome.createUrlResponse().getShortCode())
                        .shortUrl(itemOutcome.createUrlResponse().getShortUrl())
                        .build());
                if (itemOutcome.wasDuplicate()) {
                    duplicateCount++;
                } else {
                    createdCount++;
                }
            } catch (Exception isolatedItemFailure) {
                log.info("Bulk item failed for long URL [{}]: {}",
                        itemCreateRequest.getLongUrl(), isolatedItemFailure.getMessage());
                perItemResults.add(BulkCreateUrlItemResult.builder()
                        .requestedLongUrl(itemCreateRequest.getLongUrl())
                        .outcome(BulkCreateUrlItemResult.OUTCOME_FAILED)
                        .errorMessage(isolatedItemFailure.getMessage())
                        .build());
                failedCount++;
            }
        }

        return BulkCreateUrlsResponse.builder()
                .results(perItemResults)
                .createdCount(createdCount)
                .duplicateCount(duplicateCount)
                .failedCount(failedCount)
                .build();
    }

    @CircuitBreaker(name = "cassandraDatabase")
    public UrlMapping resolveActiveUrlMapping(String shortCode) {
        Timer.Sample resolutionTimerSample = Timer.start(meterRegistry);
        try {
            UrlMapping resolvedUrlMapping = doResolveActiveUrlMapping(shortCode);
            rejectExpiredUrlMapping(resolvedUrlMapping, shortCode);
            rejectDisabledUrlMapping(resolvedUrlMapping, shortCode);
            return resolvedUrlMapping;
        } finally {
            resolutionTimerSample.stop(Timer.builder("url_shortener_url_resolution_duration")
                    .description("Time taken to resolve a short code to its long URL")
                    .register(meterRegistry));
        }
    }

    @CircuitBreaker(name = "cassandraDatabase")
    public UrlMapping getUrlMappingByShortCode(String shortCode) {
        return urlMappingRepository.findById(shortCode)
                .orElseThrow(() -> new UrlNotFoundException(shortCode));
    }

    @CircuitBreaker(name = "cassandraDatabase")
    public boolean isPrivateUrlMapping(String shortCode) {
        return LinkVisibility.PRIVATE.equals(getUrlMappingByShortCode(shortCode).getVisibility());
    }

    @CircuitBreaker(name = "cassandraDatabase")
    public CreateUrlResponse patchUrlMapping(String shortCode,
                                             PatchUrlRequest patchUrlRequest,
                                             AuthenticatedAccount requestingAccount) {
        UrlMapping existingUrlMapping = getUrlMappingByShortCode(shortCode);
        linkAccessPolicy.assertCallerCanManageUrlMapping(existingUrlMapping, requestingAccount);

        if (patchUrlRequest.getLongUrl() != null) {
            existingUrlMapping.setLongUrl(normalizeAndValidateLongUrl(patchUrlRequest.getLongUrl()));
        }
        if (patchUrlRequest.getExpiresAt() != null) {
            validateExpiresAtIfPresent(patchUrlRequest.getExpiresAt());
            existingUrlMapping.setExpiresAt(patchUrlRequest.getExpiresAt());
        }
        if (patchUrlRequest.getVisibility() != null) {
            existingUrlMapping.setVisibility(patchUrlRequest.getVisibility());
        }
        if (patchUrlRequest.getStatus() != null) {
            existingUrlMapping.setStatus(patchUrlRequest.getStatus());
        }

        urlMappingRepository.save(existingUrlMapping);
        cacheService.cacheUrlMapping(existingUrlMapping);
        meterRegistry.counter("url_shortener_url_management_total", "operation", "patch").increment();
        log.info("Patched short code [{}] at the request of account [{}]",
                shortCode, requestingAccount.accountId());
        return buildCreateUrlResponse(existingUrlMapping);
    }

    @CircuitBreaker(name = "cassandraDatabase")
    public void deleteUrlMapping(String shortCode, AuthenticatedAccount requestingAccount) {
        UrlMapping existingUrlMapping = getUrlMappingByShortCode(shortCode);
        linkAccessPolicy.assertCallerCanManageUrlMapping(existingUrlMapping, requestingAccount);

        urlMappingRepository.delete(existingUrlMapping);
        urlByLongUrlRepository.deleteById(existingUrlMapping.getLongUrl());
        cacheService.evictUrlMapping(shortCode);
        try {
            clickCountByDayRepository.deleteAllClickCountsForShortCode(shortCode);
        } catch (Exception clickCleanupFailureException) {
            // Orphaned counter rows are harmless: nothing resolves to this code anymore.
            log.warn("Could not delete click counters for short code [{}]: {}",
                    shortCode, clickCleanupFailureException.toString());
        }
        meterRegistry.counter("url_shortener_url_management_total", "operation", "delete").increment();
        log.info("Deleted short code [{}] at the request of account [{}]",
                shortCode, requestingAccount.accountId());
    }

    @CircuitBreaker(name = "cassandraDatabase")
    public PreviewResponse buildPreviewForActiveUrlMapping(String shortCode) {
        UrlMapping resolvedUrlMapping = resolveActiveUrlMapping(shortCode);
        return PreviewResponse.builder()
                .shortCode(shortCode)
                .shortUrl(shortUrlBaseUrl + "/" + shortCode)
                .longUrl(resolvedUrlMapping.getLongUrl())
                .status(resolvedUrlMapping.getStatus() == null
                        ? UrlMappingStatus.ACTIVE.name()
                        : resolvedUrlMapping.getStatus().name())
                .createdAt(resolvedUrlMapping.getCreatedAt())
                .expiresAt(resolvedUrlMapping.getExpiresAt())
                .build();
    }

    private CreationOutcome createOrReturnExisting(CreateUrlRequest createUrlRequest,
                                                   String creatorIpAddress,
                                                   AuthenticatedAccount creatorAccount) {
        Timer.Sample creationTimerSample = Timer.start(meterRegistry);
        try {
            return doCreateOrReturnExisting(createUrlRequest, creatorIpAddress, creatorAccount);
        } finally {
            creationTimerSample.stop(Timer.builder("url_shortener_url_creation_duration")
                    .description("Time taken to create (or deduplicate) a shortened URL")
                    .register(meterRegistry));
        }
    }

    private CreationOutcome doCreateOrReturnExisting(CreateUrlRequest createUrlRequest,
                                                     String creatorIpAddress,
                                                     AuthenticatedAccount creatorAccount) {
        String normalizedLongUrl = normalizeAndValidateLongUrl(createUrlRequest.getLongUrl());
        validateExpiresAtIfPresent(createUrlRequest.getExpiresAt());

        Optional<UrlMapping> existingUrlMapping =
                findExistingUrlMappingByLongUrl(normalizedLongUrl);
        if (existingUrlMapping.isPresent()) {
            log.info("Deduplicated long URL; returning existing short code [{}]",
                    existingUrlMapping.get().getShortCode());
            return new CreationOutcome(buildCreateUrlResponse(existingUrlMapping.get()), true);
        }

        UrlMapping newlyCreatedUrlMapping =
                persistNewUrlMapping(createUrlRequest, normalizedLongUrl, creatorIpAddress, creatorAccount);
        cacheService.cacheUrlMapping(newlyCreatedUrlMapping);
        meterRegistry.counter("url_shortener_urls_created_total", "outcome", "created").increment();
        log.info("Created short code [{}] for long URL [{}] on behalf of account [{}]",
                newlyCreatedUrlMapping.getShortCode(), normalizedLongUrl, creatorAccount.accountId());
        return new CreationOutcome(buildCreateUrlResponse(newlyCreatedUrlMapping), false);
    }

    private UrlMapping doResolveActiveUrlMapping(String shortCode) {
        Optional<UrlMapping> cachedUrlMapping = cacheService.findCachedUrlMapping(shortCode);
        if (cachedUrlMapping.isPresent()) {
            meterRegistry.counter("url_shortener_url_resolution_total", "outcome", "cache_hit").increment();
            return cachedUrlMapping.get();
        }
        Optional<UrlMapping> databaseLookupResult = urlMappingRepository.findById(shortCode);
        if (databaseLookupResult.isEmpty()) {
            meterRegistry.counter("url_shortener_url_resolution_total", "outcome", "not_found").increment();
            throw new UrlNotFoundException(shortCode);
        }
        cacheService.cacheUrlMapping(databaseLookupResult.get());
        meterRegistry.counter("url_shortener_url_resolution_total", "outcome", "database_hit").increment();
        return databaseLookupResult.get();
    }

    private String normalizeAndValidateLongUrl(String candidateLongUrl) {
        String trimmedLongUrl = candidateLongUrl == null ? null : candidateLongUrl.trim();
        if (!UrlValidator.isValidLongUrl(trimmedLongUrl)) {
            throw new InvalidUrlException(trimmedLongUrl);
        }
        return trimmedLongUrl;
    }

    private void validateExpiresAtIfPresent(Instant expiresAt) {
        if (expiresAt != null && !expiresAt.isAfter(Instant.now())) {
            throw new InvalidUrlException("expiresAt must be in the future");
        }
    }

    private Optional<UrlMapping> findExistingUrlMappingByLongUrl(String normalizedLongUrl) {
        return urlByLongUrlRepository.findById(normalizedLongUrl)
                .flatMap(urlByLongUrl -> urlMappingRepository.findById(urlByLongUrl.getShortCode()));
    }

    private UrlMapping persistNewUrlMapping(CreateUrlRequest createUrlRequest,
                                            String normalizedLongUrl,
                                            String creatorIpAddress,
                                            AuthenticatedAccount creatorAccount) {
        Instant createdAt = Instant.now();
        String assignedShortCode = createUrlRequest.getCustomAlias() != null
                ? reserveCustomAlias(createUrlRequest.getCustomAlias())
                : generateUniqueShortCode();

        UrlMapping urlMappingToPersist = UrlMapping.builder()
                .shortCode(assignedShortCode)
                .longUrl(normalizedLongUrl)
                .customAlias(createUrlRequest.getCustomAlias())
                .createdAt(createdAt)
                .expiresAt(createUrlRequest.getExpiresAt())
                .creatorIpAddress(creatorIpAddress)
                .ownerAccountId(creatorAccount.accountId())
                .visibility(createUrlRequest.getVisibility() == null
                        ? LinkVisibility.PUBLIC
                        : createUrlRequest.getVisibility())
                .status(UrlMappingStatus.ACTIVE)
                .build();
        urlMappingRepository.save(urlMappingToPersist);
        urlByLongUrlRepository.save(new UrlByLongUrl(normalizedLongUrl, assignedShortCode));
        return urlMappingToPersist;
    }

    private String reserveCustomAlias(String requestedCustomAlias) {
        if (!UrlValidator.isValidCustomAlias(requestedCustomAlias)) {
            throw new InvalidUrlException(requestedCustomAlias);
        }
        if (UrlValidator.isReservedShortCode(requestedCustomAlias)) {
            throw new AliasAlreadyExistsException(requestedCustomAlias);
        }
        if (urlMappingRepository.existsById(requestedCustomAlias)) {
            throw new AliasAlreadyExistsException(requestedCustomAlias);
        }
        return requestedCustomAlias;
    }

    private String generateUniqueShortCode() {
        for (int collisionRetryAttempt = 0;
             collisionRetryAttempt < MAXIMUM_SHORT_CODE_COLLISION_RETRIES;
             collisionRetryAttempt++) {
            String generatedShortCode = shortCodeCounterService.nextShortCode();
            if (!urlMappingRepository.existsById(generatedShortCode)) {
                return generatedShortCode;
            }
            log.warn("Generated short code [{}] collided with an existing mapping; retrying", generatedShortCode);
        }
        throw new IllegalStateException(
                "Could not generate a unique short code after " + MAXIMUM_SHORT_CODE_COLLISION_RETRIES + " attempts");
    }

    private void rejectExpiredUrlMapping(UrlMapping resolvedUrlMapping, String shortCode) {
        if (resolvedUrlMapping.isExpiredAt(Instant.now())) {
            log.info("Short code [{}] has expired at [{}]; rejecting resolution",
                    shortCode, resolvedUrlMapping.getExpiresAt());
            throw new UrlNotFoundException(shortCode);
        }
    }

    private void rejectDisabledUrlMapping(UrlMapping resolvedUrlMapping, String shortCode) {
        if (resolvedUrlMapping.getStatus() == UrlMappingStatus.DISABLED) {
            log.info("Short code [{}] is disabled; rejecting resolution", shortCode);
            throw new LinkDisabledException(shortCode);
        }
    }

    private CreateUrlResponse buildCreateUrlResponse(UrlMapping persistedUrlMapping) {
        return CreateUrlResponse.builder()
                .shortCode(persistedUrlMapping.getShortCode())
                .shortUrl(shortUrlBaseUrl + "/" + persistedUrlMapping.getShortCode())
                .longUrl(persistedUrlMapping.getLongUrl())
                .createdAt(persistedUrlMapping.getCreatedAt())
                .expiresAt(persistedUrlMapping.getExpiresAt())
                .build();
    }

    /**
     * Distinguishes a freshly created link from a deduplicated one so bulk
     * requests can report per-item outcomes.
     */
    private record CreationOutcome(CreateUrlResponse createUrlResponse, boolean wasDuplicate) {
    }
}
