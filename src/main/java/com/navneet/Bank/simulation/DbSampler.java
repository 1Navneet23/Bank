package com.navneet.Bank.simulation;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Component
@Profile("simulate")
public class DbSampler {
    public record Summary(String waits,int maxAwaitingConnection){}
    private final JdbcTemplate jdbc;
    private final DataSource dataSource;
    private final Map<String,Integer>waits=new ConcurrentHashMap<>();
    private volatile int maxAwaiting;
    private ScheduledExecutorService scheduler;
    public  DbSampler(JdbcTemplate jdbc,DataSource dataSource){
        this.jdbc=jdbc;
        this.dataSource=dataSource;
    }
    public void start(){
        waits.clear();
        maxAwaiting=0;
        scheduler= Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleWithFixedDelay(this::sample,200,200, TimeUnit.MILLISECONDS);


    }
    public Summary stop() throws InterruptedException{
        scheduler.shutdownNow();
        scheduler.awaitTermination(2,TimeUnit.SECONDS);
        int all=waits.values().stream().mapToInt(Integer::intValue).sum();
        String text = all == 0 ? "none" : waits.entrySet().stream()
                .sorted((x, y) -> y.getValue() - x.getValue())
                .map(e -> e.getKey() + " " + Math.round(100.0 * e.getValue() / all) + "%")
                .collect(Collectors.joining(", "));
        return new Summary(text, maxAwaiting);
    }
    public long deadlocks() {
        Long n = jdbc.queryForObject(
                "select deadlocks from pg_stat_database where datname = current_database()", Long.class);
        return n == null ? 0 : n;
    }
    private void sample() {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "select coalesce(wait_event_type, 'CPU') as w, count(*) as n from pg_stat_activity "
                            + "where datname = current_database() and state = 'active' "
                            + "and pid <> pg_backend_pid() group by 1");
            for (Map<String, Object> row : rows) {
                waits.merge((String) row.get("w"), ((Number) row.get("n")).intValue(), Integer::sum);
            }
            HikariDataSource hikari = dataSource.unwrap(HikariDataSource.class);
            maxAwaiting = Math.max(maxAwaiting,
                    hikari.getHikariPoolMXBean().getThreadsAwaitingConnection());
        } catch (Exception ignored) {

        }
    }
}
