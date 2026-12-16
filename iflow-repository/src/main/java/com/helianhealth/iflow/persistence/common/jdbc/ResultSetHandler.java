package com.helianhealth.iflow.persistence.common.jdbc;

import java.sql.ResultSet;
import java.sql.SQLException;

@FunctionalInterface
public interface ResultSetHandler<R> {
    R apply(ResultSet resultSet) throws SQLException;
}
