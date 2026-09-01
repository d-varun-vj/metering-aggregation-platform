package com.metering.platform.clickhouse;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import javax.sql.DataSource;

public final class DataSourceConnectionProvider implements SqlConnectionProvider {

    private final DataSource dataSource;

    public DataSourceConnectionProvider(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource is required");
    }

    @Override
    public Connection openConnection() throws SQLException {
        return dataSource.getConnection();
    }
}
