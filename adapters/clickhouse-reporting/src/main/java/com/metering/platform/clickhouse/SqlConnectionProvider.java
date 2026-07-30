package com.metering.platform.clickhouse;

import java.sql.Connection;
import java.sql.SQLException;

@FunctionalInterface
public interface SqlConnectionProvider {

    Connection openConnection() throws SQLException;
}
