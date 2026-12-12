package com.navneet.Bank.simulation;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class DataSeeder {
    public static final BigDecimal INITIAL_BALANCE=new BigDecimal("100000.00");
    private static final String STATUS_RULE="case when cust_id%100=0 then 'FROZEN' else 'ACTIVE' end";
    private final JdbcTemplate jdbc;
    public DataSeeder(JdbcTemplate jdbc){
        this.jdbc=jdbc;
    }
    public void seedAccounts(int count){
        Integer existing=jdbc.queryForObject("select count(*) from account",Integer.class);
        if(existing!=null && existing==count){
            return;
        }
        jdbc.execute("TRUNCATE failed_transaction,transaction_audit,bank_transaction,"+"transaction_request,account,customer RESTART IDENTITY CASCADE");
        jdbc.update("insert into customer(name,contact)"+"select 'Customer'||g,'9'||lpad(g::text,9,0)"+"from generate_series(1,cast(?as int))g",count);
        jdbc.update("insert into account(cust_id, balance, status) "
                + "select customer_id, ?, " + STATUS_RULE.replace("cust_id", "customer_id")
                + " from customer order by customer_id", INITIAL_BALANCE);
    }
    public void reset() {
        jdbc.execute("TRUNCATE TABLE failed_transaction, transaction_audit, bank_transaction, "
                + "transaction_request RESTART IDENTITY");
        jdbc.update("update account set balance = ?, status = " + STATUS_RULE, INITIAL_BALANCE);
        jdbc.execute("VACUUM ANALYZE account");
    }

}
