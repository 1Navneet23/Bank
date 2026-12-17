package com.navneet.Bank.controllers;

import com.navneet.Bank.dto.Api.*;
import com.navneet.Bank.dto.TxnResult;
import com.navneet.Bank.services.AccountService;
import com.navneet.Bank.services.AuthService;
import com.navneet.Bank.services.QueryService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@RestController
@RequestMapping("/api")
public class BankController {

    private static final int MAX_ID_LENGTH = 20;

    private final AccountService accountService;
    private final QueryService queries;
    private final AuthService authService;

    public BankController(AccountService accountService, QueryService queries, AuthService authService) {
        this.accountService = accountService;
        this.queries = queries;
        this.authService = authService;
    }



    @PostMapping("/auth/register")
    public ResponseEntity<Map<String, UUID>> register(@RequestBody Register body) {
        UUID id = authService.register(
                body.name() == null ? null : body.name().trim(), body.contact(),
                body.username() == null ? null : body.username().trim(), body.password());
        return ResponseEntity.status(201).body(Map.of("accountId", id));
    }

    @PostMapping("/auth/login")
    public Token login(@RequestBody Login body) {
        return authService.login(body.username(), body.password());
    }


    @PostMapping("/accounts")
    public ResponseEntity<Map<String, UUID>> open(@RequestBody CreateAccount body) {
        UUID id = accountService.openAccount(body.name() == null ? null : body.name().trim(), body.contact());
        return ResponseEntity.status(201).body(Map.of("accountId", id));
    }


    @GetMapping("/me/accounts")
    public List<AccountView> mine(@AuthenticationPrincipal Jwt jwt) {
        Long customerId = customerId(jwt);
        return customerId == null ? List.of() : queries.accountsOfCustomer(customerId);
    }

    @GetMapping("/accounts/{id}")
    public AccountView account(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        requireOwner(jwt, id);
        return queries.account(id);
    }


    @GetMapping("/accounts/by-contact/{contact}")
    public List<AccountView> byContact(@PathVariable String contact) {
        return queries.accountsByContact(contact);
    }

    @GetMapping("/accounts/{id}/transactions")
    public List<TxnView> history(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        requireOwner(jwt, id);
        return queries.history(id);
    }



    @PostMapping("/accounts/{id}/deposit")
    public ResponseEntity<TxnResult> deposit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                             @RequestBody Money body) {
        requireOwner(jwt, id);
        return respond(accountService.deposit(idOrNew(body.transactionId()), id, body.amount()));
    }

    @PostMapping("/accounts/{id}/withdraw")
    public ResponseEntity<TxnResult> withdraw(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                              @RequestBody Money body) {
        requireOwner(jwt, id);
        return respond(accountService.withdraw(idOrNew(body.transactionId()), id, body.amount()));
    }

    @PostMapping("/accounts/{id}/transfer")
    public ResponseEntity<TxnResult> transfer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                              @RequestBody Transfer body) {
        requireOwner(jwt, id);          // only the source account must be yours
        return respond(accountService.transfer(idOrNew(body.transactionId()), id,
                body.toAccountId(), body.amount()));
    }



    @PatchMapping("/accounts/{id}/status")
    public AccountView changeStatus(@PathVariable UUID id, @RequestBody StatusChange body) {
        if (body.status() == null) {
            throw new IllegalArgumentException("Status is required");
        }
        accountService.changeStatus(id, body.status());
        return queries.account(id);
    }

    @GetMapping("/admin/accounts")
    public List<AccountView> allAccounts(@RequestParam(defaultValue = "0") int page) {
        return queries.allAccounts(page);
    }

    @GetMapping("/admin/problems")
    public List<ProblemView> problems() {
        return queries.recentProblems();
    }

    @GetMapping("/admin/summary")
    public Summary summary() {
        return queries.summary();
    }



    private static Long customerId(Jwt jwt) {
        Number n = jwt.getClaim("customerId");
        return n == null ? null : n.longValue();
    }

    private void requireOwner(Jwt jwt, UUID accountId) {
        if ("ADMIN".equals(jwt.getClaimAsString("role"))) {
            return;
        }
        Long mine = customerId(jwt);
        Long owner = queries.account(accountId).customerId();
        if (mine == null || !mine.equals(owner)) {
            throw new AccessDeniedException("Not your account");
        }
    }

    private static String idOrNew(String given) {
        if (given == null || given.isBlank()) {
            return "S" + Long.toString(System.currentTimeMillis(), 36)
                    + Integer.toString(ThreadLocalRandom.current().nextInt(1_679_616), 36);
        }
        String id = given.trim();
        if (id.length() > MAX_ID_LENGTH) {
            throw new IllegalArgumentException("transactionId must be at most 20 characters");
        }
        return id;
    }


    private static ResponseEntity<TxnResult> respond(TxnResult r) {
        int code = switch (r.status()) {
            case SUCCESS -> 201;
            case FAILED -> 500;
            case REJECTED -> switch (r.category()) {
                case ACCOUNT_NOT_FOUND -> 404;
                case DUPLICATE_TRANSACTION -> 409;
                case INVALID_TRANSACTION -> 400;
                default -> 422;
            };
        };
        return ResponseEntity.status(code).body(r);
    }
}