package com.navneet.Bank.services;

import com.navneet.Bank.entities.AppUser;
import com.navneet.Bank.entities.Customer;
import com.navneet.Bank.entities.Role;
import com.navneet.Bank.repositories.AccountRepository;
import com.navneet.Bank.repositories.AppUserRepository;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AuthService{
    private final AccountService accountService;
    private final AccountRepository accounts;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;

    public AuthService(AccountService accountService, AccountRepository accounts,
                       AppUserRepository users, PasswordEncoder encoder) {
        this.accountService = accountService;
        this.accounts = accounts;
        this.users = users;
        this.encoder = encoder;
    }
    @Transactional
    public UUID register(String name,String contact,String username,String password){
        if(username==null||!username.matches("[A-Za-z0-9_]{3,30}")){
            throw new IllegalArgumentException("Username must be 3 to 30 letters");
        }
        if(password==null||password.length()<6||password.length()>72){
            throw new IllegalArgumentException("Password must be 6 to 72 character");
        }
        if(users.existsByUsername(username)){
            throw new IllegalArgumentException("Username already taken");
        }
        UUID accountId=accountService.openAccount(name,contact);
        Customer customer=accounts.findById(accountId).orElseThrow().getCustomer();
        AppUser user=new AppUser();
        user.setUsername(username);
        user.setPassword(encoder.encode(password));
        user.setRole(Role.CUSTOMER);
        user.setCustomer(customer);
        users.save(user);
        return accountId;
    }
}
