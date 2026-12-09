package dev.bum.ticket_service.config.database;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManagerFactory;
import javax.sql.DataSource;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TicketDataSourceRoutingTest {

    @Test
    void usesReplicaOnlyForAnOptedInReadOnlyTransaction() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            TestPropertyValues.of(
                    "spring.datasource.url=jdbc:h2:mem:primary",
                    "app.ticket.datasource.replica.url=jdbc:h2:mem:replica"
            ).applyTo(context);
            context.register(TicketDataSourceConfiguration.class, TestConfig.class);
            context.refresh();

            Queries queries = context.getBean(Queries.class);
            assertThat(queries.replica()).isEqualTo("jdbc:h2:mem:replica");
            assertThat(queries.freshRead()).isEqualTo("jdbc:h2:mem:primary");
            assertThat(queries.markedWrite()).isEqualTo("jdbc:h2:mem:primary");
            assertThat(context.getBean(OuterTransaction.class).joinReplicaRead())
                    .containsExactly("jdbc:h2:mem:primary", "jdbc:h2:mem:primary");
            assertThat(queries.replica()).isEqualTo("jdbc:h2:mem:replica");
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAspectJAutoProxy(proxyTargetClass = true)
    @EnableTransactionManagement
    @EnableConfigurationProperties(DataSourceProperties.class)
    static class TestConfig {
        @Bean
        LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource) {
            LocalContainerEntityManagerFactoryBean factory = new LocalContainerEntityManagerFactoryBean();
            factory.setDataSource(dataSource);
            factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            factory.setPackagesToScan(TicketDataSourceRoutingTest.class.getPackageName());
            return factory;
        }

        @Bean
        JpaTransactionManager transactionManager(EntityManagerFactory factory) {
            return new JpaTransactionManager(factory);
        }

        @Bean
        Queries queries(DataSource dataSource) {
            return new Queries(new JdbcTemplate(dataSource));
        }

        @Bean
        OuterTransaction outerTransaction(Queries queries) {
            return new OuterTransaction(queries);
        }
    }

    static class Queries {
        private final JdbcTemplate jdbc;

        Queries(JdbcTemplate jdbc) {
            this.jdbc = jdbc;
        }

        @ReplicaRead
        @Transactional(readOnly = true)
        public String replica() {
            return connectionUrl();
        }

        @Transactional(readOnly = true)
        public String freshRead() {
            return connectionUrl();
        }

        @ReplicaRead
        @Transactional
        public String markedWrite() {
            return connectionUrl();
        }

        private String connectionUrl() {
            return jdbc.execute((ConnectionCallback<String>) connection -> connection.getMetaData().getURL());
        }
    }

    static class OuterTransaction {
        private final Queries queries;

        OuterTransaction(Queries queries) {
            this.queries = queries;
        }

        @Transactional
        public List<String> joinReplicaRead() {
            return List.of(queries.replica(), queries.freshRead());
        }
    }
}
