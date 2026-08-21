package com.example.url_shortener.service;

import com.example.url_shortener.exception.AccountAlreadyExistsException;
import com.example.url_shortener.exception.ForbiddenOperationException;
import com.example.url_shortener.model.Account;
import com.example.url_shortener.model.AccountStatus;
import com.example.url_shortener.model.dto.CreateAccountRequest;
import com.example.url_shortener.model.dto.CreateAccountResponse;
import com.example.url_shortener.repository.AccountRepository;
import com.example.url_shortener.security.AccountRole;
import com.example.url_shortener.security.ApiKeyHasher;
import com.example.url_shortener.security.AuthenticatedAccount;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@Service
public class AccountManagementService {

    private static final String API_KEY_PREFIX = "sk_";
    private static final int API_KEY_RANDOM_HEX_CHARACTERS = 32;

    private final AccountRepository accountRepository;

    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${app.security.bootstrap-admin-api-key}")
    private String bootstrapAdminApiKey;

    /**
     * Idempotently seeds the bootstrap ADMIN account so the system is usable on
     * a fresh deployment. The default key MUST be overridden via
     * BOOTSTRAP_ADMIN_API_KEY in any real environment.
     */
    @PostConstruct
    public void bootstrapDefaultAdminAccount() {
        String bootstrapAdminApiKeyHash = ApiKeyHasher.hashApiKey(bootstrapAdminApiKey);
        if (accountRepository.existsById(bootstrapAdminApiKeyHash)) {
            return;
        }
        Account bootstrapAdminAccount = Account.builder()
                .apiKeyHash(bootstrapAdminApiKeyHash)
                .accountId("acc_" + UUID.randomUUID())
                .accountName("bootstrap-admin")
                .role(AccountRole.ADMIN.name())
                .status(AccountStatus.ACTIVE.name())
                .createdAt(Instant.now())
                .build();
        accountRepository.save(bootstrapAdminAccount);
        log.warn("Bootstrapped default admin account; if BOOTSTRAP_ADMIN_API_KEY is unset the "
                + "documented development key is ACTIVE and must be rotated before production use");
    }

    public CreateAccountResponse createAccount(CreateAccountRequest createAccountRequest,
                                               AuthenticatedAccount requestingAccount) {
        AccountRole requestedRole = resolveRequestedRole(createAccountRequest, requestingAccount);

        String generatedRawApiKey = generateRawApiKey();
        Instant createdAt = Instant.now();
        Account newlyCreatedAccount = Account.builder()
                .apiKeyHash(ApiKeyHasher.hashApiKey(generatedRawApiKey))
                .accountId("acc_" + UUID.randomUUID())
                .accountName(createAccountRequest.getAccountName().trim())
                .role(requestedRole.name())
                .status(AccountStatus.ACTIVE.name())
                .createdAt(createdAt)
                .build();
        accountRepository.save(newlyCreatedAccount);
        log.info("Created account [{}] with role [{}] at the request of [{}]",
                newlyCreatedAccount.getAccountId(), requestedRole, requestingAccount.accountId());

        return CreateAccountResponse.builder()
                .accountId(newlyCreatedAccount.getAccountId())
                .accountName(newlyCreatedAccount.getAccountName())
                .role(requestedRole.name())
                .apiKey(generatedRawApiKey)
                .createdAt(createdAt)
                .build();
    }

    public CreateAccountResponse describeCurrentAccount(AuthenticatedAccount authenticatedAccount) {
        return CreateAccountResponse.builder()
                .accountId(authenticatedAccount.accountId())
                .accountName(authenticatedAccount.accountName())
                .role(authenticatedAccount.role().name())
                .createdAt(null)
                .build();
    }

    private AccountRole resolveRequestedRole(CreateAccountRequest createAccountRequest,
                                             AuthenticatedAccount requestingAccount) {
        String requestedRoleName = createAccountRequest.getRole() == null
                ? AccountRole.USER.name()
                : createAccountRequest.getRole().trim().toUpperCase();
        AccountRole requestedRole;
        try {
            requestedRole = AccountRole.valueOf(requestedRoleName);
        } catch (IllegalArgumentException unknownRoleException) {
            throw new ForbiddenOperationException("Unknown role [" + requestedRoleName + "]");
        }
        if (requestedRole == AccountRole.ADMIN && !requestingAccount.isAdmin()) {
            throw new ForbiddenOperationException("Only ADMIN accounts may create additional ADMIN accounts");
        }
        return requestedRole;
    }

    private String generateRawApiKey() {
        byte[] randomBytes = new byte[API_KEY_RANDOM_HEX_CHARACTERS / 2];
        secureRandom.nextBytes(randomBytes);
        return API_KEY_PREFIX + HexFormat.of().formatHex(randomBytes);
    }
}
