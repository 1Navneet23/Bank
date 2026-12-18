package com.navneet.Bank.services;

import com.navneet.Bank.entities.AppUser;
import com.navneet.Bank.entities.Customer;
import com.navneet.Bank.entities.Role;
import com.navneet.Bank.repositories.AccountRepository;
import com.navneet.Bank.repositories.AppUserRepository;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.navneet.Bank.dto.Api.Token;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
public class AuthService{
    private final AccountService accountService;
    private final AccountRepository accounts;
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwtEncoder;
    private final String dummyHash;
    public AuthService(AccountService accountService, AccountRepository accounts,
                       AppUserRepository users, PasswordEncoder encoder,JwtEncoder jwtEncoder,String dummyHash) {
        this.accountService = accountService;
        this.accounts = accounts;
        this.users = users;
        this.encoder = encoder;
        this.jwtEncoder=jwtEncoder;
        this.dummyHash = encoder.encode("not-a-real-password");
    }
    @Transactional
    public UUID register(String name,String contact,String username,String password){
        if(username==null||!username.matches("[A-Za-z0-9_]{3,30}")){
            throw new IllegalArgumentException("Username must be 3 to 30 characters: letters, digits or _");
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
    @Transactional(readOnly = true)
    public Token login(String username, String password) {
        AppUser user = users.findByUsername(username == null ? "" : username.trim()).orElse(null);
        String hash = user == null ? dummyHash : user.getPassword();
        boolean passwordOk = password != null && encoder.matches(password, hash);
        if (user == null || !passwordOk) {
            throw new BadCredentialsException("Wrong username or password");
        }
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .subject(user.getUsername())
                .issuedAt(now)
                .expiresAt(now.plus(1, ChronoUnit.HOURS))
                .claim("role", user.getRole().name());
        if (user.getCustomer() != null) {
            claims.claim("customerId", user.getCustomer().getId());
        }
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims.build())).getTokenValue();
        return new Token(token, user.getRole().name());
    }
}
