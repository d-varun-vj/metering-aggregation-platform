package com.metering.platform.reporting.runtime;

import java.time.Duration;
import java.util.Objects;

public final class ClickHousePoolConfiguration {

    private final String jdbcUrl;
    private final String username;
    private final String password;
    private final String poolName;
    private final int maximumPoolSize;
    private final int minimumIdle;
    private final Duration connectionTimeout;
    private final Duration validationTimeout;
    private final Duration idleTimeout;
    private final Duration maximumLifetime;
    private final String connectionTestQuery;

    public ClickHousePoolConfiguration(
            String jdbcUrl,
            String username,
            String password,
            String poolName,
            int maximumPoolSize,
            int minimumIdle,
            Duration connectionTimeout,
            Duration validationTimeout,
            Duration idleTimeout,
            Duration maximumLifetime,
            String connectionTestQuery
    ) {
        this.jdbcUrl = requireText(jdbcUrl, "jdbcUrl");
        this.username = requireText(username, "username");
        this.password = Objects.requireNonNull(password, "password is required");
        this.poolName = requireText(poolName, "poolName");
        if (maximumPoolSize < 1) {
            throw new IllegalArgumentException("maximumPoolSize must be at least one");
        }
        if (minimumIdle < 0 || minimumIdle > maximumPoolSize) {
            throw new IllegalArgumentException("minimumIdle must be between zero and maximumPoolSize");
        }
        this.maximumPoolSize = maximumPoolSize;
        this.minimumIdle = minimumIdle;
        this.connectionTimeout = requireAtLeast(connectionTimeout, "connectionTimeout", Duration.ofMillis(250));
        this.validationTimeout = requireAtLeast(validationTimeout, "validationTimeout", Duration.ofMillis(250));
        if (this.validationTimeout.compareTo(this.connectionTimeout) >= 0) {
            throw new IllegalArgumentException("validationTimeout must be less than connectionTimeout");
        }
        this.idleTimeout = requireZeroOrAtLeast(idleTimeout, "idleTimeout", Duration.ofSeconds(10));
        this.maximumLifetime = requireZeroOrAtLeast(maximumLifetime, "maximumLifetime", Duration.ofSeconds(30));
        this.connectionTestQuery = connectionTestQuery == null || connectionTestQuery.isBlank()
                ? null
                : connectionTestQuery;
    }

    public String jdbcUrl() {
        return jdbcUrl;
    }

    public String username() {
        return username;
    }

    public String password() {
        return password;
    }

    public String poolName() {
        return poolName;
    }

    public int maximumPoolSize() {
        return maximumPoolSize;
    }

    public int minimumIdle() {
        return minimumIdle;
    }

    public Duration connectionTimeout() {
        return connectionTimeout;
    }

    public Duration validationTimeout() {
        return validationTimeout;
    }

    public Duration idleTimeout() {
        return idleTimeout;
    }

    public Duration maximumLifetime() {
        return maximumLifetime;
    }

    public String connectionTestQuery() {
        return connectionTestQuery;
    }

    private static String requireText(String value, String name) {
        Objects.requireNonNull(value, name + " is required");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }

    private static Duration requireAtLeast(Duration value, String name, Duration minimum) {
        Objects.requireNonNull(value, name + " is required");
        if (value.compareTo(minimum) < 0) {
            throw new IllegalArgumentException(name + " must be at least " + minimum);
        }
        return value;
    }

    private static Duration requireZeroOrAtLeast(Duration value, String name, Duration minimum) {
        Objects.requireNonNull(value, name + " is required");
        if (!value.isZero() && value.compareTo(minimum) < 0) {
            throw new IllegalArgumentException(name + " must be zero or at least " + minimum);
        }
        return value;
    }
}
