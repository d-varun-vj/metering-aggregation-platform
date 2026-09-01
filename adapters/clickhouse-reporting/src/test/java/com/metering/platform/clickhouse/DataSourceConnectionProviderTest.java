package com.metering.platform.clickhouse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.lang.reflect.Array;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

class DataSourceConnectionProviderTest {

    @Test
    void requiresADataSource() {
        assertThatNullPointerException()
                .isThrownBy(() -> new DataSourceConnectionProvider(null))
                .withMessage("dataSource is required");
    }

    @Test
    void delegatesEveryConnectionBorrowAndReturnsTheExactLogicalConnection() throws Exception {
        Connection first = connection(new AtomicInteger());
        Connection second = connection(new AtomicInteger());
        Deque<Connection> available = new ArrayDeque<>();
        available.add(first);
        available.add(second);
        AtomicInteger borrows = new AtomicInteger();
        DataSource dataSource = dataSource(available, borrows);
        DataSourceConnectionProvider provider = new DataSourceConnectionProvider(dataSource);

        assertThat(provider.openConnection()).isSameAs(first);
        assertThat(provider.openConnection()).isSameAs(second);
        assertThat(borrows).hasValue(2);
    }

    @Test
    void tryWithResourcesClosesTheBorrowedLogicalConnection() throws Exception {
        AtomicInteger closes = new AtomicInteger();
        Connection logicalConnection = connection(closes);
        Deque<Connection> available = new ArrayDeque<>();
        available.add(logicalConnection);
        DataSourceConnectionProvider provider = new DataSourceConnectionProvider(
                dataSource(available, new AtomicInteger()));

        try (Connection borrowed = provider.openConnection()) {
            assertThat(borrowed).isSameAs(logicalConnection);
            assertThat(closes).hasValue(0);
        }

        assertThat(closes).hasValue(1);
    }

    private static DataSource dataSource(Deque<Connection> available, AtomicInteger borrows) {
        return (DataSource) Proxy.newProxyInstance(
                DataSource.class.getClassLoader(),
                new Class<?>[]{DataSource.class},
                (proxy, method, arguments) -> {
                    if (method.getName().equals("getConnection") && method.getParameterCount() == 0) {
                        borrows.incrementAndGet();
                        return available.removeFirst();
                    }
                    return defaultValue(method.getReturnType());
                });
    }

    private static Connection connection(AtomicInteger closes) {
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, arguments) -> {
                    if (method.getName().equals("close")) {
                        closes.incrementAndGet();
                    }
                    return defaultValue(method.getReturnType());
                });
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive() || type == void.class) {
            return null;
        }
        return Array.get(Array.newInstance(type, 1), 0);
    }
}
