package com.helianhealth.iflow.persistence.common.jdbc;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.function.Consumer;

/**
 * JDBC 仓储事务和查询支持。
 */
public abstract class JdbcBaseDAO {

    protected final Logger logger = LoggerFactory.getLogger(getClass());
    protected final ObjectMapper objectMapper;
    protected final DataSource dataSource;
    private final TransactionTemplate transactions;

    protected JdbcBaseDAO(ObjectMapper objectMapper, DataSource dataSource) {
        this.objectMapper = objectMapper;
        this.dataSource = dataSource;
        DataSourceTransactionManager transactionManager = new DataSourceTransactionManager(dataSource);
        transactionManager.setRollbackOnCommitFailure(true);
        this.transactions = new TransactionTemplate(transactionManager);
    }

    protected String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex.getMessage(), ex);
        }
    }

    protected <T> T readValue(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (IOException ex) {
            throw new IllegalStateException(ex.getMessage(), ex);
        }
    }

    protected <T> T readValue(String json, TypeReference<T> typeReference) {
        try {
            return objectMapper.readValue(json, typeReference);
        } catch (IOException ex) {
            throw new IllegalStateException(ex.getMessage(), ex);
        }
    }

    protected <R> R getWithTransaction(TransactionalFunction<R> function) {
        // 使用同一数据源的执行记录和索引共享事务连接。
        return transactions.execute(status -> {
            Connection tx = DataSourceUtils.getConnection(dataSource);
            try {
                return function.apply(tx);
            } catch (SQLException ex) {
                throw new IllegalStateException(ex.getMessage(), ex);
            } finally {
                DataSourceUtils.releaseConnection(tx, dataSource);
            }
        });
    }

    protected void withTransaction(Consumer<Connection> consumer) {
        getWithTransaction(
                connection -> {
                    consumer.accept(connection);
                    return null;
                });
    }

    protected <R> R queryWithTransaction(String sql, QueryFunction<R> function) {
        return getWithTransaction(tx -> query(tx, sql, function));
    }

    protected <R> R query(Connection tx, String sql, QueryFunction<R> function) {
        try (Query q = new Query(objectMapper, tx, sql)) {
            return function.apply(q);
        } catch (SQLException ex) {
            throw new IllegalStateException(ex.getMessage(), ex);
        }
    }

    protected void execute(Connection tx, String sql, ExecuteFunction function) {
        try (Query q = new Query(objectMapper, tx, sql)) {
            function.apply(q);
        } catch (SQLException ex) {
            throw new IllegalStateException(ex.getMessage(), ex);
        }
    }

    protected void executeWithTransaction(String sql, ExecuteFunction function) {
        withTransaction(tx -> execute(tx, sql, function));
    }
}
