package dev.bum.ticket_service.config.database;

import com.zaxxer.hikari.HikariDataSource;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.datasource.LazyConnectionDataSourceProxy;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty("app.ticket.datasource.replica.url")
class TicketDataSourceConfiguration {

    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    HikariDataSource ticketPrimaryPool(DataSourceProperties properties) {
        return pool(properties, properties.determineUrl(), "ticket-primary");
    }

    @Bean
    HikariDataSource ticketReplicaPool(
            DataSourceProperties properties,
            @Value("${app.ticket.datasource.replica.url}") String url,
            @Value("${app.ticket.datasource.replica.pool.size:6}") int poolSize) {
        HikariDataSource pool = pool(properties, url, "ticket-replica");
        pool.setMaximumPoolSize(poolSize);
        pool.setReadOnly(true);
        pool.setMaxLifetime(120_000);
        pool.setIdleTimeout(60_000);
        return pool;
    }

    @Bean
    @Primary
    DataSource dataSource(
            @Qualifier("ticketPrimaryPool") HikariDataSource primary,
            @Qualifier("ticketReplicaPool") HikariDataSource replica,
            ReplicaReadAspect replicaReadAspect) {
        AbstractRoutingDataSource readOnlyRoutes = new AbstractRoutingDataSource() {
            @Override
            protected Object determineCurrentLookupKey() {
                return replicaReadAspect.requested();
            }

            @Override
            public Connection getConnection() throws SQLException {
                Connection connection = super.getConnection();
                try {
                    connection.setReadOnly(true);
                    return connection;
                } catch (SQLException exception) {
                    try {
                        connection.close();
                    } catch (SQLException closeException) {
                        exception.addSuppressed(closeException);
                    }
                    throw exception;
                }
            }
        };
        readOnlyRoutes.setTargetDataSources(Map.of(Boolean.TRUE, replica));
        readOnlyRoutes.setDefaultTargetDataSource(primary);
        readOnlyRoutes.afterPropertiesSet();

        // 읽기 전용 JDBC 커넥션 중 명시적으로 허용한 경우에만 복제본 풀을 선택한다.
        LazyConnectionDataSourceProxy dataSource = new LazyConnectionDataSourceProxy(primary);
        dataSource.setReadOnlyDataSource(readOnlyRoutes);
        return dataSource;
    }

    @Bean
    ReplicaReadAspect replicaReadAspect() {
        return new ReplicaReadAspect();
    }

    private HikariDataSource pool(DataSourceProperties properties, String url, String name) {
        HikariDataSource pool = properties.initializeDataSourceBuilder()
                .type(HikariDataSource.class).url(url).build();
        pool.setPoolName(name);
        pool.setMinimumIdle(0);
        pool.setConnectionTimeout(4_000);
        pool.setValidationTimeout(2_000);
        return pool;
    }

    @Aspect
    @Order(Ordered.HIGHEST_PRECEDENCE)
    static class ReplicaReadAspect {
        private final ThreadLocal<Boolean> replicaRead = new ThreadLocal<>();

        @Around("@annotation(dev.bum.ticket_service.config.database.ReplicaRead)")
        public Object route(ProceedingJoinPoint invocation) throws Throwable {
            // 이미 실행 중인 트랜잭션의 데이터 소스 선택을 변경하지 않는다.
            if (TransactionSynchronizationManager.isActualTransactionActive() || requested()) {
                return invocation.proceed();
            }

            replicaRead.set(true);
            try {
                return invocation.proceed();
            } finally {
                replicaRead.remove();
            }
        }

        boolean requested() {
            return Boolean.TRUE.equals(replicaRead.get());
        }
    }
}
