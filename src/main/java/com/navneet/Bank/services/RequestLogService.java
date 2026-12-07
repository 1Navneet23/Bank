package com.navneet.Bank.services;

import com.navneet.Bank.entities.TransactionRequest;
import com.navneet.Bank.repositories.TransactionRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RequestLogService {
    private final TransactionRequestRepository repo;
    public RequestLogService(TransactionRequestRepository repo){
        this.repo=repo;
    }
    @Transactional()
    public void record(TransactionRequest r){
        repo.save(r);
    }
}
