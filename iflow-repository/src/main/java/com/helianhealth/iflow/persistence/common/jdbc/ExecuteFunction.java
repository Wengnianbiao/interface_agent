package com.helianhealth.iflow.persistence.common.jdbc;

import java.sql.SQLException;

@FunctionalInterface
public interface ExecuteFunction {
    void apply(Query query) throws SQLException;
}
