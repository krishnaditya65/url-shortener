package com.example.url_shortener.service;

import com.example.url_shortener.exception.ForbiddenOperationException;
import com.example.url_shortener.model.LinkVisibility;
import com.example.url_shortener.model.UrlMapping;
import com.example.url_shortener.security.AuthenticatedAccount;
import org.springframework.stereotype.Component;

/**
 * Centralizes ownership/visibility rules so every entry point (management,
 * stats, preview) enforces them identically.
 *
 * <p>Rules:</p>
 * <ul>
 *   <li>Manage (edit/delete/stats of private links): the owning account or any
 *       ADMIN.</li>
 *   <li>View metadata: PUBLIC links are readable by anyone; PRIVATE links only
 *       by callers who could manage them.</li>
 *   <li>Redirects are always public — a short link shared with someone must
 *       keep working for them; visibility governs metadata access, not
 *       resolution.</li>
 * </ul>
 */
@Component
public class LinkAccessPolicy {

    public void assertCallerCanManageUrlMapping(UrlMapping urlMapping, AuthenticatedAccount authenticatedAccount) {
        if (authenticatedAccount.isAdmin() || authenticatedAccount.ownsAccount(urlMapping.getOwnerAccountId())) {
            return;
        }
        throw new ForbiddenOperationException(
                "Account [" + authenticatedAccount.accountId() + "] may not manage short code ["
                        + urlMapping.getShortCode() + "] owned by another account");
    }

    public void assertCallerCanViewMetadata(UrlMapping urlMapping, AuthenticatedAccount authenticatedAccount) {
        if (urlMapping.getVisibility() == null || urlMapping.getVisibility() == LinkVisibility.PUBLIC) {
            return;
        }
        assertCallerCanManageUrlMapping(urlMapping, authenticatedAccount);
    }
}
