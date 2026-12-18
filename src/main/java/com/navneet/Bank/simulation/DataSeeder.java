package com.navneet.Bank.simulation;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@Profile("simulate")
public class DataSeeder {

    public static final BigDecimal INITIAL_BALANCE = new BigDecimal("100000.00");

    private final JdbcTemplate jdbc;

    public DataSeeder(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void seedAccounts(int count) {
        jdbc.execute("""
                TRUNCATE TABLE failed_transaction, transaction_audit, bank_transaction,
                               transaction_request, account, customer
                RESTART IDENTITY CASCADE
                """);

        jdbc.update("""
                INSERT INTO customer(name, contact)
                SELECT 'Customer ' || g, '9' || lpad(g::text, 9, '0')
                FROM generate_series(1, cast(? as int)) g
                """, count);

        jdbc.update("""
                INSERT INTO account(cust_id, balance, status)
                SELECT customer_id, cast(? as numeric),
                       CASE WHEN customer_id % 100 = 0 THEN 'FROZEN' ELSE 'ACTIVE' END
                FROM customer
                ORDER BY customer_id
                """, INITIAL_BALANCE);
    }


    public void reset() {
        jdbc.execute("""
                TRUNCATE TABLE failed_transaction, transaction_audit, bank_transaction,
                               transaction_request
                RESTART IDENTITY
                """);

        jdbc.update("""
                UPDATE account
                SET balance = cast(? as numeric),
                    status = CASE WHEN cust_id % 100 = 0 THEN 'FROZEN' ELSE 'ACTIVE' END
                """, INITIAL_BALANCE);

        jdbc.execute("VACUUM ANALYZE account");
    }
}