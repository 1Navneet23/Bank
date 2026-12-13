package com.navneet.Bank.simulation;

import com.navneet.Bank.dto.TxnRequest;
import com.navneet.Bank.executions.RunList;
import com.navneet.Bank.executions.TransactionExecutor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

@Component
@Profile("simulate")
public class SimulationRunner implements CommandLineRunner {
    private final DataSeeder seeder;
    private final WorkloadGenerator generator;
    private final TransactionExecutor executor;
    private final DbSampler sampler;
    private final JdbcTemplate jdbc;

    @Value("${sim.transactions:50000}")
    private int transactions;
    @Value("${sim.threads:1,5,10,20}")
    private String threadCounts;
    @Value("${sim.accounts:1000}")
    private int accounts;
    @Value("${sim.seed:42}")
    private int seed;

    public SimulationRunner(DataSeeder seeder, WorkloadGenerator generator,
                            TransactionExecutor executor, DbSampler sampler, JdbcTemplate jdbc) {
        this.seeder = seeder;
        this.generator = generator;
        this.executor = executor;
        this.sampler = sampler;
        this.jdbc = jdbc;
    }

    @Override
    public void run(String... args) throws Exception {
        seeder.seedAccounts(accounts);

        List<UUID> ids = jdbc.queryForList("select id from account order by id", UUID.class);
        if (ids.size() != accounts) {
            throw new IllegalStateException("Expected " + accounts + " accounts but found " + ids.size());
        }
        List<TxnRequest> workload = generator.generate(ids, transactions, seed);
        verifyAccountsExist(workload);
        BigDecimal expectedStart = DataSeeder.INITIAL_BALANCE.multiply(BigDecimal.valueOf(ids.size()));
        seeder.reset();   // warm-up run, not recorded
        executor.run(workload.subList(0, Math.min(2000, workload.size())), 5);

        StringBuilder out = new StringBuilder();
        out.append(String.format(Locale.ROOT, "Workload: %d requests, %d accounts, seed %d%n%n",
                workload.size(), ids.size(), seed));
        out.append("| Workers | Time (ms) | Successful | Rejected | Failed | TPS "
                + "| Max waiting for connection | Active-session waits | Deadlocks | Checks |\n");
        out.append("|---|---|---|---|---|---|---|---|---|---|\n");

        for (String text : threadCounts.split(",")) {
            int threads = Integer.parseInt(text.trim());
            seeder.reset();
            long deadlocksBefore = sampler.deadlocks();
            sampler.start();
            RunList r = executor.run(workload, threads);
            DbSampler.Summary s = sampler.stop();
            long deadlocks = sampler.deadlocks() - deadlocksBefore;

            out.append(String.format(Locale.ROOT, "| %d | %d | %d | %d | %d | %.1f | %d | %s | %d | %s |%n",
                    r.worker(), r.millis(), r.successful(), r.rejected(), r.failed(), r.tps(),
                    s.maxAwaitingConnection(), s.waits(), deadlocks,
                    check(expectedStart, r, workload.size())));
        }
        System.out.println(out);
        Files.writeString(Path.of("performance-results.md"), out.toString());
    }

    private String check(BigDecimal expectedStart, RunList r, int totalRequests) {
        BigDecimal actual = money("select coalesce(sum(balance), 0) from account");
        BigDecimal deposits = money("select coalesce(sum(amount), 0) from bank_transaction "
                + "where status = 'SUCCESS' and transaction_type = 'DEPOSIT'");
        BigDecimal withdrawals = money("select coalesce(sum(amount), 0) from bank_transaction "
                + "where status = 'SUCCESS' and transaction_type = 'WITHDRAWAL'");
        Integer negative = jdbc.queryForObject("select count(*) from account where balance < 0", Integer.class);
        Integer successRows = jdbc.queryForObject(
                "select count(*) from bank_transaction where status = 'SUCCESS'", Integer.class);
        Integer requestRows = jdbc.queryForObject("select count(*) from transaction_request", Integer.class);

        BigDecimal expected = expectedStart.add(deposits).subtract(withdrawals);
        boolean ok = actual.compareTo(expected) == 0
                && negative != null && negative == 0
                && successRows != null && successRows == r.successful()
                && requestRows != null && requestRows == totalRequests;
        return ok ? "OK" : "MISMATCH balance=" + actual + "/" + expected + " negative=" + negative
                           + " successRows=" + successRows + " requestRows=" + requestRows;
    }

    private BigDecimal money(String sql) {
        BigDecimal v = jdbc.queryForObject(sql, BigDecimal.class);
        return v == null ? BigDecimal.ZERO : v;
    }

    private void verifyAccountsExist(List<TxnRequest> workload) {
        Set<UUID> used = new HashSet<>();
        for (TxnRequest r : workload) {
            if (r.sourceId() != null) used.add(r.sourceId());
            if (r.destinationId() != null) used.add(r.destinationId());
        }
        Set<UUID> inDb = new HashSet<>(jdbc.queryForList("select id from account", UUID.class));
        used.removeAll(inDb);
        if (!used.isEmpty()) {
            throw new IllegalStateException(used.size() + " workload account ids do not exist in the database");
        }

    }
}
