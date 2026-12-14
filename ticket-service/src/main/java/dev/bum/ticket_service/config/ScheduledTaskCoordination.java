package dev.bum.ticket_service.config;

import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.ticket.scheduler.coordination.enabled", havingValue = "true")
public class ScheduledTaskCoordination {

    private static final int LOCK_NAMESPACE = 8443;

    private final DataSource dataSource;

    @Around("@annotation(org.springframework.scheduling.annotation.Scheduled)"
            + " && !within(dev.bum.ticket_service.service.captcha.CaptchaImagePool)")
    public Object runWithDatabaseLock(ProceedingJoinPoint task) throws Throwable {
        int taskKey = (task.getSignature().getDeclaringTypeName() + "#" + task.getSignature().getName()).hashCode();
        // A separate connection scopes the lock to this invocation without changing the task's transactions.
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                boolean acquired;
                try (var statement = connection.prepareStatement("select pg_try_advisory_xact_lock(?, ?)")) {
                    statement.setInt(1, LOCK_NAMESPACE);
                    statement.setInt(2, taskKey);
                    try (var rows = statement.executeQuery()) {
                        acquired = rows.next() && rows.getBoolean(1);
                    }
                }
                return acquired ? task.proceed() : null;
            } finally {
                connection.rollback();
            }
        }
    }
}
