package com.navneet.Bank.controllers;

import com.navneet.Bank.services.AccountService;
import com.navneet.Bank.simulation.DbSampler;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class BankController {
    private static final int MAX_ID_LENGTH=20;
    private final AccountService accountService;
    private final QueryService queries;
    public BankController(AccountService accountService, QueryService queries){
        this.accountService=accountService;
        this.queries=queries;
    }
    @PostMapping("/accounts")
    public ResponseEntity<Map<String, UUID>>open(@RequestBody CreateAccount body){
        UUID id=accountService.openAccount(body.name()==null?null:body.name().trim(),body.contact());
        return ResponseEntity.status(201).body(Map.of("accountId", id));
    }
    @GetMapping("/accounts/{id}")
    public AccountView account(@PathVariable UUID id) {
        return queries.account(id);
    }

    @GetMapping("/accounts/by-contact/{contact}")
    public List<AccountView> byContact(@PathVariable String contact) {
        return queries.accountsByContact(contact);
    }

    @GetMapping("/accounts/{id}/transactions")
    public List<TxnView> history(@PathVariable UUID id) {
        return queries.history(id);
    }
    @PostMapping("/accounts/{id}/deposit")
    public ResponseEntity<TxnResult> deposit(@PathVariable UUID id, @RequestBody Money body) {
        return respond(accountService.deposit(idOrNew(body.transactionId()), id, body.amount()));
    }

    @PostMapping("/accounts/{id}/withdraw")
    public ResponseEntity<TxnResult> withdraw(@PathVariable UUID id, @RequestBody Money body) {
        return respond(accountService.withdraw(idOrNew(body.transactionId()), id, body.amount()));
    }

    @PostMapping("/accounts/{id}/transfer")
    public ResponseEntity<TxnResult> transfer(@PathVariable UUID id, @RequestBody Transfer body) {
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
    public DbSampler.Summary summary() {
        return queries.summary();
    }

}
