package com.example.url_shortener.controller;

import com.example.url_shortener.model.dto.CreateAccountRequest;
import com.example.url_shortener.model.dto.CreateAccountResponse;
import com.example.url_shortener.security.AuthenticatedAccount;
import com.example.url_shortener.service.AccountManagementService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountManagementService accountManagementService;

    @PostMapping
    public ResponseEntity<CreateAccountResponse> createAccount(
            @Valid @RequestBody CreateAccountRequest createAccountRequest,
            HttpServletRequest httpServletRequest) {
        AuthenticatedAccount requestingAccount = AuthenticatedAccount.fromRequest(httpServletRequest);
        CreateAccountResponse createAccountResponse =
                accountManagementService.createAccount(createAccountRequest, requestingAccount);
        return ResponseEntity.status(HttpStatus.CREATED).body(createAccountResponse);
    }

    @GetMapping("/me")
    public CreateAccountResponse describeCurrentAccount(HttpServletRequest httpServletRequest) {
        AuthenticatedAccount authenticatedAccount = AuthenticatedAccount.fromRequest(httpServletRequest);
        return accountManagementService.describeCurrentAccount(authenticatedAccount);
    }
}
