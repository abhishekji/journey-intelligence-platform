package com.acme.journey.common.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class ClickHouseConfig {

    @Bean(destroyMethod = "close")
    DataSource dataSource(@Value("${app.clickhouse.url}") String url,
                          @Value("${app.clickhouse.user}") String user,
                          @Value("${app.clickhouse.password}") String password,
                          @Value("${app.clickhouse.pool-size:10}") int poolSize) {
        HikariConfig config = new HikariConfig();
        config.setDriverClassName("com.clickhouse.jdbc.ClickHouseDriver");
        config.setJdbcUrl(url);
        config.setUsername(user);
        config.setPassword(password);
        config.setMaximumPoolSize(poolSize);
        config.setMinimumIdle(2);
        config.setPoolName("clickhouse");
        // Fail fast so API calls report a ClickHouse outage instead of hanging.
        config.setConnectionTimeout(5000);
        config.setInitializationFailTimeout(-1);
        return new HikariDataSource(config);
    }

    @Bean
    JdbcTemplate clickHouseJdbcTemplate(DataSource ds) {
        JdbcTemplate template = new JdbcTemplate(ds);
        template.setQueryTimeout(30);
        return template;
    }
}
