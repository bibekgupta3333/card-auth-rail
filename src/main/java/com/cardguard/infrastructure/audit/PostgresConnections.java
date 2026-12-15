package com.cardguard.infrastructure.audit;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import java.sql.Connection;
import java.sql.SQLException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "cardguard.store", havingValue = "redis")
public class PostgresConnections {
    private final HikariDataSource pool;

    public PostgresConnections(
            @Value("${cardguard.postgres.url:jdbc:postgresql://localhost:5432/cardguard}") String url,
            @Value("${cardguard.postgres.user:cardguard}") String user,
            @Value("${cardguard.postgres.password:}") String password) {
        var config = new HikariConfig();
        config.setPoolName("cardguard-audit");
        config.setJdbcUrl(url);
        config.setUsername(user);
        config.setPassword(password);
        config.addDataSourceProperty("connectTimeout", "5");
        config.addDataSourceProperty("socketTimeout", "10");
        config.setMaximumPoolSize(4);
        config.setMinimumIdle(0);
        config.setConnectionTimeout(5_000);
        config.setInitializationFailTimeout(-1);
        pool = new HikariDataSource(config);
    }

    public Connection open() throws SQLException {
        return pool.getConnection();
    }

    @PreDestroy
    public void close() {
        pool.close();
    }
}
