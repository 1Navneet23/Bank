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
import com.navneet.Bank.exceptions.AccountNotFoundException;
import com.navneet.Bank.util.LogMask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
    private static final Logger log=LoggerFactory.getLogger(BankController.class);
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
    @PostMapping("/me/accounts")
    public ResponseEntity<Map<String, UUID>> openMine(@AuthenticationPrincipal Jwt jwt) {
        Long customerId = customerId(jwt);
        if (customerId == null) {
            throw new AccessDeniedException("Only customers can open accounts here");
        }
        return ResponseEntity.status(201).body(Map.of("accountId", accountService.openAdditionalAccount(customerId)));
    }

    @GetMapping("/accounts/{id}")
    public AccountView account(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        requireReadAccess(jwt, id);
        return queries.account(id);
    }


    @GetMapping("/accounts/by-contact/{contact}")
    public List<AccountView> byContact(@PathVariable String contact) {
        return queries.accountsByContact(contact);
    }

    @GetMapping("/accounts/{id}/transactions")
    public List<TxnView> history(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        requireReadAccess(jwt, id);
        return queries.history(id);
    }




    @PostMapping("/accounts/{id}/deposit")
    public ResponseEntity<TxnResult> deposit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                             @RequestBody Money body) {
        requireMoneyAccess(jwt, id);
        log.info("event=REQUEST user={} op=DEPOSIT account={}", jwt.getSubject(), LogMask.account(id));
        return respond(accountService.deposit(requireId(body.transactionId()), id, body.amount()));
    }

    @PostMapping("/accounts/{id}/withdraw")
    public ResponseEntity<TxnResult> withdraw(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                              @RequestBody Money body) {
        requireMoneyAccess(jwt, id);
        log.info("event=REQUEST user={} op=WITHDRAWAL account={}", jwt.getSubject(), LogMask.account(id));
        return respond(accountService.withdraw(requireId(body.transactionId()), id, body.amount()));
    }

    @PostMapping("/accounts/{id}/transfer")
    public ResponseEntity<TxnResult> transfer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                              @RequestBody Transfer body) {
        requireMoneyAccess(jwt, id);
        log.info("event=REQUEST user={} op=TRANSFER account={}", jwt.getSubject(), LogMask.account(id));
        return respond(accountService.transfer(requireId(body.transactionId()), id,
                body.toAccountId(), body.amount()));
    }



    @PatchMapping("/accounts/{id}/status")
    public AccountView changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                    @RequestBody StatusChange body) {
        if (body.status() == null) {
            throw new IllegalArgumentException("Status is required");
        }
        accountService.freezeOrActivate(id, body.status());
        log.info("event=STATUS_REQUEST user={} account={} to={}", jwt.getSubject(), LogMask.account(id), body.status());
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

     private static boolean isAdmin(Jwt jwt){
        return "ADMIN".equals(jwt.getClaimAsString("role"));
     }
    private void requireReadAccess(Jwt jwt, UUID accountId) {
        if (!isAdmin(jwt)) requireOwner(jwt, accountId);
    }
    private void requireMoneyAccess(Jwt jwt, UUID accountId) {
        if (isAdmin(jwt)) throw new AccessDeniedException("Admins cannot move customers' money");
        requireOwner(jwt, accountId);
    }
    private void requireOwner(Jwt jwt, UUID accountId) {
        Long mine = customerId(jwt);
        Long owner;
        try {
            owner = queries.account(accountId).customerId();
        } catch (AccountNotFoundException e) {
            throw new AccessDeniedException("Not your account");   // same answer as "someone else's"
        }
        if (mine == null || !mine.equals(owner)) {
            throw new AccessDeniedException("Not your account");
        }
    }
    private static String requireId(String given) {
        if (given == null || given.isBlank()) {
            throw new IllegalArgumentException("transactionId is required");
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