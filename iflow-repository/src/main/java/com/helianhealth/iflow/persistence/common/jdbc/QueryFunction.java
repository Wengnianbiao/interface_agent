package com.helianhealth.iflow.persistence.common.jdbc;

import java.sql.SQLException;

@FunctionalInterface
public interface QueryFunction<R> {
    R apply(Query query) throws SQLException;
}
