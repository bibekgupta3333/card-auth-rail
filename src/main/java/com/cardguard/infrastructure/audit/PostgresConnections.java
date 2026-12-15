package com.cardguard.infrastructure.audit;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "cardguard.store", havingValue = "redis")
public class PostgresConnections {
    private final String url;
    private final Properties properties = new Properties();

    public PostgresConnections(
            @Value("${cardguard.postgres.url:jdbc:postgresql://localhost:5432/cardguard}") String url,
            @Value("${cardguard.postgres.user:cardguard}") String user,
            @Value("${cardguard.postgres.password:}") String password) {
        this.url = url;
        properties.setProperty("user", user);
        properties.setProperty("password", password);
        properties.setProperty("connectTimeout", "5");
        properties.setProperty("socketTimeout", "10");
    }

    public Connection open() throws SQLException {
        return DriverManager.getConnection(url, properties);
    }
}
