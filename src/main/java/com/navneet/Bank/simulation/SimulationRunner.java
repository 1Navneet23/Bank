package com.navneet.Bank.simulation;

import com.navneet.Bank.executions.TransactionExecutor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Profile("simulate")
public class SimulationRunner implements CommandLineRunner {
    private final DataSeeder seeder;
    private final WorkloadGenerator generator;
    private final TransactionExecutor executor;
    private final DbSampler sampler;
    private final JdbcTemplate jdbc;

    @Value("${sim.transactions:50000}") private int transactions;
    @Value("${sim.threads:1,5,10,20}") private String threadCounts;
    @Value("${sim.accounts:1000}") private int accounts;
    @Value("${sim.seed:42}") private long seed;
    public SimulationRunner(DataSeeder seeder, WorkloadGenerator generator,
                            TransactionExecutor executor, DbSampler sampler, JdbcTemplate jdbc) {
        this.seeder = seeder;
        this.generator = generator;
        this.executor = executor;
        this.sampler = sampler;
        this.jdbc = jdbc;
    }

}
