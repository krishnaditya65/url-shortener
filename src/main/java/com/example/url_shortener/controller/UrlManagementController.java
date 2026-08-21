package com.example.url_shortener.controller;

import com.example.url_shortener.model.dto.CreateUrlResponse;
import com.example.url_shortener.model.dto.PatchUrlRequest;
import com.example.url_shortener.model.dto.UrlStatsResponse;
import com.example.url_shortener.security.AuthenticatedAccount;
import com.example.url_shortener.service.ClickAnalyticsService;
import com.example.url_shortener.service.LinkAccessPolicy;
import com.example.url_shortener.service.QrCodeService;
import com.example.url_shortener.service.UrlShortenerService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/urls")
@RequiredArgsConstructor
public class UrlManagementController {

    private final UrlShortenerService urlShortenerService;

    private final ClickAnalyticsService clickAnalyticsService;

    private final QrCodeService qrCodeService;

    private final LinkAccessPolicy linkAccessPolicy;

    @Value("${app.short-url.base-url}")
    private String shortUrlBaseUrl;

    @Value("${app.qr-codes.default-size}")
    private int qrCodeDefaultSize;

    @Value("${app.qr-codes.min-size}")
    private int qrCodeMinimumSize;

    @Value("${app.qr-codes.max-size}")
    private int qrCodeMaximumSize;

    @PatchMapping("/{shortCode}")
    public CreateUrlResponse patchUrlMapping(@PathVariable String shortCode,
                                             @Valid @RequestBody PatchUrlRequest patchUrlRequest,
                                             HttpServletRequest httpServletRequest) {
        AuthenticatedAccount requestingAccount = AuthenticatedAccount.fromRequest(httpServletRequest);
        return urlShortenerService.patchUrlMapping(shortCode, patchUrlRequest, requestingAccount);
    }

    @DeleteMapping("/{shortCode}")
    public ResponseEntity<Void> deleteUrlMapping(@PathVariable String shortCode,
                                                 HttpServletRequest httpServletRequest) {
        AuthenticatedAccount requestingAccount = AuthenticatedAccount.fromRequest(httpServletRequest);
        urlShortenerService.deleteUrlMapping(shortCode, requestingAccount);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @GetMapping("/{shortCode}/stats")
    public UrlStatsResponse getUrlStats(@PathVariable String shortCode,
                                        HttpServletRequest httpServletRequest) {
        AuthenticatedAccount requestingAccount = AuthenticatedAccount.fromRequest(httpServletRequest);
        var resolvedUrlMapping = urlShortenerService.getUrlMappingByShortCode(shortCode);
        linkAccessPolicy.assertCallerCanViewMetadata(resolvedUrlMapping, requestingAccount);
        return clickAnalyticsService.buildStatsResponse(resolvedUrlMapping);
    }

    /**
     * Renders a QR code pointing at the public short URL. Gated like other
     * metadata: PRIVATE links require the owner or an admin.
     */
    @GetMapping(value = "/{shortCode}/qr", produces = MediaType.IMAGE_PNG_VALUE)
    public byte[] getQrCode(@PathVariable String shortCode,
                            @RequestParam(required = false) Integer size,
                            HttpServletRequest httpServletRequest) {
        AuthenticatedAccount requestingAccount = AuthenticatedAccount.fromRequest(httpServletRequest);
        var resolvedUrlMapping = urlShortenerService.getUrlMappingByShortCode(shortCode);
        linkAccessPolicy.assertCallerCanViewMetadata(resolvedUrlMapping, requestingAccount);

        int effectiveQrSize = size == null ? qrCodeDefaultSize : size;
        effectiveQrSize = Math.max(qrCodeMinimumSize, Math.min(qrCodeMaximumSize, effectiveQrSize));
        String shortUrlToEncode = shortUrlBaseUrl + "/" + shortCode;
        return qrCodeService.generateQrCodePng(shortUrlToEncode, effectiveQrSize);
    }
}
