package com.example.url_shortener.security;

import com.example.url_shortener.exception.InvalidApiKeyException;
import com.example.url_shortener.model.Account;
import com.example.url_shortener.model.AccountStatus;
import com.example.url_shortener.repository.AccountRepository;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Resolves a presented API key to an authenticated account. Because the
 * accounts table is partitioned by API key hash, authentication costs one
 * primary-key read regardless of how many accounts exist.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class ApiAuthenticationService {

    private final AccountRepository accountRepository;

    @CircuitBreaker(name = "cassandraDatabase")
    public AuthenticatedAccount resolveAccountByApiKey(String presentedApiKey) {
        String presentedApiKeyHash = ApiKeyHasher.hashApiKey(presentedApiKey);
        Optional<Account> matchingAccount = accountRepository.findById(presentedApiKeyHash);
        if (matchingAccount.isEmpty()) {
            throw new InvalidApiKeyException();
        }
        Account account = matchingAccount.get();
        if (!AccountStatus.ACTIVE.name().equals(account.getStatus())) {
            log.warn("Rejected API key for disabled account [{}]", account.getAccountId());
            throw new InvalidApiKeyException();
        }
        return new AuthenticatedAccount(
                account.getAccountId(),
                account.getAccountName(),
                AccountRole.valueOf(account.getRole()));
    }
}
