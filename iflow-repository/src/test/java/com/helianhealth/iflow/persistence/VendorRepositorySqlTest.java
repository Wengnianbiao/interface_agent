package com.helianhealth.iflow.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.helianhealth.iflow.common.domain.metadata.workflow.WorkflowDef;
import com.helianhealth.iflow.common.domain.metadata.workflow.WorkflowSchedule;
import com.helianhealth.iflow.common.domain.run.ExecutionSearch;
import com.helianhealth.iflow.common.domain.run.StartWorkflowRequest;
import com.helianhealth.iflow.common.domain.statistics.ExecutionStatistics;
import com.helianhealth.iflow.core.dao.ExecutionDAO;
import com.helianhealth.iflow.core.dao.IndexDAO;
import com.helianhealth.iflow.core.dao.MetadataDAO;
import com.helianhealth.iflow.core.execution.tasks.SystemTaskRegistry;
import com.helianhealth.iflow.core.model.TaskModel;
import com.helianhealth.iflow.core.model.WorkflowModel;
import com.helianhealth.iflow.persistence.common.util.PayloadTruncator;
import com.helianhealth.iflow.persistence.kingbase.config.KingbaseRepositoryConfiguration;
import com.helianhealth.iflow.persistence.kingbase.dao.KingbaseExecutionDAO;
import com.helianhealth.iflow.persistence.kingbase.dao.KingbaseIndexDAO;
import com.helianhealth.iflow.persistence.kingbase.dao.KingbaseMetadataDAO;
import com.helianhealth.iflow.persistence.kingbase.dao.KingbaseWorkflowScheduleDAO;
import com.helianhealth.iflow.persistence.mysql.config.MySqlRepositoryConfiguration;
import com.helianhealth.iflow.persistence.mysql.dao.MySqlExecutionDAO;
import com.helianhealth.iflow.persistence.mysql.dao.MySqlIndexDAO;
import com.helianhealth.iflow.persistence.mysql.dao.MySqlMetadataDAO;
import com.helianhealth.iflow.persistence.mysql.dao.MySqlWorkflowScheduleDAO;
import com.helianhealth.iflow.persistence.opengauss.config.OpenGaussRepositoryConfiguration;
import com.helianhealth.iflow.persistence.opengauss.dao.OpenGaussExecutionDAO;
import com.helianhealth.iflow.persistence.opengauss.dao.OpenGaussIndexDAO;
import com.helianhealth.iflow.persistence.opengauss.dao.OpenGaussMetadataDAO;
import com.helianhealth.iflow.persistence.opengauss.dao.OpenGaussWorkflowScheduleDAO;
import com.helianhealth.iflow.persistence.oracle.config.OracleRepositoryConfiguration;
import com.helianhealth.iflow.persistence.oracle.dao.OracleExecutionDAO;
import com.helianhealth.iflow.persistence.oracle.dao.OracleIndexDAO;
import com.helianhealth.iflow.persistence.oracle.dao.OracleMetadataDAO;
import com.helianhealth.iflow.persistence.oracle.dao.OracleWorkflowScheduleDAO;
import com.helianhealth.iflow.persistence.postgres.config.PostgresRepositoryConfiguration;
import com.helianhealth.iflow.persistence.postgres.dao.PostgresExecutionDAO;
import com.helianhealth.iflow.persistence.postgres.dao.PostgresIndexDAO;
import com.helianhealth.iflow.persistence.postgres.dao.PostgresMetadataDAO;
import com.helianhealth.iflow.persistence.postgres.dao.PostgresWorkflowScheduleDAO;
import com.helianhealth.iflow.persistence.sqlserver.config.SqlServerRepositoryConfiguration;
import com.helianhealth.iflow.persistence.sqlserver.dao.SqlServerExecutionDAO;
import com.helianhealth.iflow.persistence.sqlserver.dao.SqlServerIndexDAO;
import com.helianhealth.iflow.persistence.sqlserver.dao.SqlServerMetadataDAO;
import com.helianhealth.iflow.persistence.sqlserver.dao.SqlServerWorkflowScheduleDAO;
import com.helianhealth.iflow.scheduler.dao.WorkflowScheduleDAO;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.io.Reader;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VendorRepositorySqlTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @ParameterizedTest
    @MethodSource("vendorMappings")
    void configurationActivatesExactVendorBeans(
            String type,
            Class<? extends ExecutionDAO> executionClass,
            Class<? extends MetadataDAO> metadataClass,
            Class<? extends IndexDAO> indexClass,
            Class<? extends WorkflowScheduleDAO> scheduleClass) {
        try (var context = createContext(Map.of("iflow.repository.type", type))) {
            assertInstanceOf(executionClass, context.getBean(ExecutionDAO.class));
            assertInstanceOf(metadataClass, context.getBean(MetadataDAO.class));
            assertInstanceOf(indexClass, context.getBean(IndexDAO.class));
            assertInstanceOf(scheduleClass, context.getBean(WorkflowScheduleDAO.class));
        }
    }

    private static Stream<Arguments> vendorMappings() {
        return Stream.of(
                Arguments.of("mysql", MySqlExecutionDAO.class, MySqlMetadataDAO.class,
                        MySqlIndexDAO.class, MySqlWorkflowScheduleDAO.class),
                Arguments.of("postgres", PostgresExecutionDAO.class, PostgresMetadataDAO.class,
                        PostgresIndexDAO.class, PostgresWorkflowScheduleDAO.class),
                Arguments.of("postgresql", PostgresExecutionDAO.class, PostgresMetadataDAO.class,
                        PostgresIndexDAO.class, PostgresWorkflowScheduleDAO.class),
                Arguments.of("oracle", OracleExecutionDAO.class, OracleMetadataDAO.class,
                        OracleIndexDAO.class, OracleWorkflowScheduleDAO.class),
                Arguments.of("sqlserver", SqlServerExecutionDAO.class, SqlServerMetadataDAO.class,
                        SqlServerIndexDAO.class, SqlServerWorkflowScheduleDAO.class),
                Arguments.of("opengauss", OpenGaussExecutionDAO.class, OpenGaussMetadataDAO.class,
                        OpenGaussIndexDAO.class, OpenGaussWorkflowScheduleDAO.class),
                Arguments.of("kingbase", KingbaseExecutionDAO.class, KingbaseMetadataDAO.class,
                        KingbaseIndexDAO.class, KingbaseWorkflowScheduleDAO.class));
    }

    @Test
    void missingOrLegacyPropertyDoesNotActivateAnyRepository() {
        try (var unset = createContext(Map.of())) {
            assertTrue(unset.getBeansOfType(ExecutionDAO.class).isEmpty());
            assertTrue(unset.getBeansOfType(MetadataDAO.class).isEmpty());
            assertTrue(unset.getBeansOfType(IndexDAO.class).isEmpty());
            assertTrue(unset.getBeansOfType(WorkflowScheduleDAO.class).isEmpty());
        }
        try (var legacy = createContext(Map.of("agent.repository.vendor", "mysql"))) {
            assertTrue(legacy.getBeansOfType(ExecutionDAO.class).isEmpty());
            assertTrue(legacy.getBeansOfType(MetadataDAO.class).isEmpty());
            assertTrue(legacy.getBeansOfType(IndexDAO.class).isEmpty());
            assertTrue(legacy.getBeansOfType(WorkflowScheduleDAO.class).isEmpty());
        }
    }

    @Test
    void mysqlSqlContractsAndExecutionTransactionConsistency() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        try (var conn = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(conn, new FileSystemResource("../docs/init_mysql/02_schema.sql"));
        }
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of("iflow.repository.type", "mysql")));
            context.registerBean(DataSource.class, () -> dataSource);
            context.registerBean(ObjectMapper.class, () -> MAPPER);
            context.registerBean(SystemTaskRegistry.class, () -> new SystemTaskRegistry(Set.of()));
            context.register(MySqlRepositoryConfiguration.class);
            context.refresh();

            var execution = context.getBean(ExecutionDAO.class);
            var index = context.getBean(IndexDAO.class);
            var workflow = workflow("mysql-tx-1", "demo", WorkflowModel.Status.RUNNING);
            var search = new ExecutionSearch.WorkflowQuery(List.of("demo"), null, List.of(), null, null, null, null, 1, 10);

            var txTemplate = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
            txTemplate.executeWithoutResult(status -> {
                execution.createWorkflow(workflow);
                assertNotNull(execution.getWorkflow("mysql-tx-1"));
                assertEquals(1, index.searchWorkflows(search).getTotal());
                status.setRollbackOnly();
            });
            assertNull(execution.getWorkflow("mysql-tx-1"));
            assertEquals(0, index.searchWorkflows(search).getTotal());
        }
    }

    @Test
    void postgresAndOpenGaussAndKingbaseSqlContracts() throws Exception {
        // PostgreSQL
        MockJdbc pgMock = mockJdbc();
        var pgExec = new PostgresExecutionDAO(pgMock.dataSource, MAPPER, mock(IndexDAO.class), PayloadTruncator.MAX_CHARS);
        pgExec.createWorkflow(workflow("pg-1", "demo", WorkflowModel.Status.RUNNING));
        verify(pgMock.connection).prepareStatement(contains("ON CONFLICT (workflow_type, workflow_id) DO NOTHING"));
        var pgMeta = new PostgresMetadataDAO(pgMock.dataSource, MAPPER);
        when(pgMock.resultSet.next()).thenReturn(true, false);
        when(pgMock.resultSet.getObject(1)).thenReturn(1);
        pgMeta.updateWorkflowTags("demo", 1, List.of("a"));
        verify(pgMock.connection).prepareStatement(contains("jsonb_set(CAST(json_data AS jsonb)"));
        reset(pgMock.connection);
        when(pgMock.connection.prepareStatement(anyString())).thenReturn(pgMock.statement);
        when(pgMock.resultSet.next()).thenReturn(false);
        pgMeta.createWorkflowDef(WorkflowDef.builder().route("demo").version(1).name("demo").build());
        verify(pgMock.connection).prepareStatement("SELECT pg_advisory_xact_lock(?, ?)");

        var pgIndex = new PostgresIndexDAO(pgMock.dataSource, MAPPER, new SystemTaskRegistry(Set.of()));
        pgIndex.indexWorkflow(workflow("pg-1", "demo", WorkflowModel.Status.RUNNING));
        verify(pgMock.connection).prepareStatement(contains("ON CONFLICT (workflow_id) DO UPDATE SET"));
        pgIndex.indexTask(task("t-1", "pg-1"));
        ArgumentCaptor<String> pgTaskUpsert = ArgumentCaptor.forClass(String.class);
        verify(pgMock.connection, atLeastOnce()).prepareStatement(pgTaskUpsert.capture());
        assertTrue(pgTaskUpsert.getAllValues().stream().anyMatch(sql ->
                sql.contains("ON CONFLICT (task_id) DO UPDATE SET")
                        && sql.contains("WHERE excluded.update_time >= task_index.update_time")
                        && !sql.split("DO UPDATE SET")[1].contains("async_task =")));

        // openGauss
        MockJdbc ogMock = mockJdbc();
        var ogExec = new OpenGaussExecutionDAO(ogMock.dataSource, MAPPER, mock(IndexDAO.class), PayloadTruncator.MAX_CHARS);
        ogExec.createWorkflow(workflow("og-1", "demo", WorkflowModel.Status.RUNNING));
        verify(ogMock.connection).prepareStatement(contains("ON DUPLICATE KEY UPDATE NOTHING"));
        var ogMeta = new OpenGaussMetadataDAO(ogMock.dataSource, MAPPER);
        when(ogMock.resultSet.next()).thenReturn(false);
        ogMeta.createWorkflowDef(WorkflowDef.builder().route("demo").version(1).name("demo").build());
        verify(ogMock.connection).prepareStatement("SELECT pg_advisory_xact_lock(?, ?)");
        var ogIndex = new OpenGaussIndexDAO(ogMock.dataSource, MAPPER, new SystemTaskRegistry(Set.of()));
        ogIndex.indexWorkflow(workflow("og-1", "demo", WorkflowModel.Status.RUNNING));
        verify(ogMock.connection).prepareStatement(contains("WHERE excluded.update_time >= workflow_index.update_time"));

        // Kingbase
        MockJdbc kbMock = mockJdbc();
        var kbExec = new KingbaseExecutionDAO(kbMock.dataSource, MAPPER, mock(IndexDAO.class), PayloadTruncator.MAX_CHARS);
        kbExec.createWorkflow(workflow("kb-1", "demo", WorkflowModel.Status.RUNNING));
        verify(kbMock.connection).prepareStatement(contains("ON CONFLICT (workflow_type, workflow_id) DO NOTHING"));
        var kbMeta = new KingbaseMetadataDAO(kbMock.dataSource, MAPPER);
        when(kbMock.resultSet.next()).thenReturn(false);
        kbMeta.createWorkflowDef(WorkflowDef.builder().route("demo").version(1).name("demo").build());
        verify(kbMock.connection).prepareStatement("LOCK TABLE meta_workflow_def IN SHARE ROW EXCLUSIVE MODE");

        // Duplicate key SQLState 23505 across Postgres / openGauss / Kingbase schedules
        for (WorkflowScheduleDAO scheduleDAO : List.of(
                new PostgresWorkflowScheduleDAO(pgMock.dataSource, MAPPER),
                new OpenGaussWorkflowScheduleDAO(ogMock.dataSource, MAPPER),
                new KingbaseWorkflowScheduleDAO(kbMock.dataSource, MAPPER))) {
            PreparedStatement dupStmt = mock(PreparedStatement.class);
            Connection dupConn = mock(Connection.class);
            DataSource dupDs = mock(DataSource.class);
            when(dupDs.getConnection()).thenReturn(dupConn);
            when(dupConn.prepareStatement(anyString())).thenReturn(dupStmt);
            when(dupStmt.executeUpdate()).thenThrow(new SQLException("duplicate key", "23505"));
            WorkflowScheduleDAO target = switch (scheduleDAO.getClass().getSimpleName()) {
                case "PostgresWorkflowScheduleDAO" -> new PostgresWorkflowScheduleDAO(dupDs, MAPPER);
                case "OpenGaussWorkflowScheduleDAO" -> new OpenGaussWorkflowScheduleDAO(dupDs, MAPPER);
                default -> new KingbaseWorkflowScheduleDAO(dupDs, MAPPER);
            };
            assertThrows(IllegalArgumentException.class, () -> target.create(sampleSchedule("dup")));
        }
    }

    @Test
    void oracleSqlAndClobContracts() throws Exception {
        MockJdbc mock = mockJdbc();
        var execution = new OracleExecutionDAO(mock.dataSource, MAPPER, mock(IndexDAO.class), PayloadTruncator.MAX_CHARS);
        execution.createWorkflow(workflow("ora-1", "demo", WorkflowModel.Status.RUNNING));
        verify(mock.connection).prepareStatement(contains("IGNORE_ROW_ON_DUPKEY_INDEX(workflow_pending (workflow_type, workflow_id))"));
        verify(mock.statement, atLeastOnce()).setClob(eq(3), any(Reader.class));

        var metadata = new OracleMetadataDAO(mock.dataSource, MAPPER);
        when(mock.resultSet.next()).thenReturn(false);
        metadata.createWorkflowDef(WorkflowDef.builder().route("demo").version(1).name("demo").build());
        verify(mock.connection).prepareStatement("LOCK TABLE meta_workflow_def IN SHARE ROW EXCLUSIVE MODE");
        verify(mock.statement, atLeastOnce()).setClob(eq(3), any(Reader.class));
        reset(mock.connection);
        when(mock.connection.prepareStatement(anyString())).thenReturn(mock.statement);
        when(mock.resultSet.next()).thenReturn(true, false);
        when(mock.resultSet.getObject(1)).thenReturn(1);
        metadata.updateWorkflowTags("demo", 1, List.of("tag"));
        verify(mock.connection).prepareStatement(contains("JSON_MERGEPATCH(json_data, JSON_OBJECT('tags' VALUE ? FORMAT JSON RETURNING CLOB)"));

        var index = new OracleIndexDAO(mock.dataSource, MAPPER, new SystemTaskRegistry(Set.of()));
        index.indexWorkflow(workflow("ora-1", "demo", WorkflowModel.Status.COMPLETED));
        verify(mock.connection).prepareStatement(contains("DECLARE incoming workflow_index%ROWTYPE;"));
        verify(mock.statement, atLeastOnce()).setInt(eq(6), eq(1));
        index.workflows(new ExecutionStatistics.Query(0, 1000, "demo", false, "totalCount", true, 1, 10));
        verify(mock.connection).prepareStatement(contains("DBMS_LOB.COMPARE"));
        verify(mock.connection).prepareStatement(contains("OFFSET 0 ROWS FETCH NEXT 10 ROWS ONLY"));

        var schedule = new OracleWorkflowScheduleDAO(mock.dataSource, MAPPER);
        schedule.findDue(Instant.now(), 5);
        verify(mock.connection).prepareStatement(contains("enabled = 1 AND next_run_at <= ? ORDER BY next_run_at, name OFFSET 0 ROWS FETCH NEXT 5 ROWS ONLY"));
        schedule.advance(sampleSchedule("ora-sched"), Instant.now().plusSeconds(60));
        verify(mock.connection).prepareStatement(contains("DBMS_LOB.COMPARE(input_json, ?) = 0"));

        when(mock.statement.executeUpdate()).thenThrow(new SQLException("ORA-00001", "23000", 1));
        assertThrows(IllegalArgumentException.class, () -> schedule.create(sampleSchedule("ora-dup")));
    }

    @Test
    void sqlServerSqlContracts() throws Exception {
        MockJdbc mock = mockJdbc();
        var execution = new SqlServerExecutionDAO(mock.dataSource, MAPPER, mock(IndexDAO.class), PayloadTruncator.MAX_CHARS);
        execution.createWorkflow(workflow("ss-1", "demo", WorkflowModel.Status.RUNNING));
        verify(mock.connection).prepareStatement(contains("MERGE INTO workflow_pending WITH (HOLDLOCK) AS stored"));
        execution.getInProgressTaskCount("HTTP");
        verify(mock.connection).prepareStatement("SELECT COUNT_BIG(*) FROM task_in_progress WHERE task_def_name = ?");

        var metadata = new SqlServerMetadataDAO(mock.dataSource, MAPPER);
        when(mock.resultSet.next()).thenReturn(false);
        metadata.createWorkflowDef(WorkflowDef.builder().route("demo").version(1).name("demo").build());
        verify(mock.connection).prepareStatement(contains("WITH (UPDLOCK, HOLDLOCK)"));
        reset(mock.connection);
        when(mock.connection.prepareStatement(anyString())).thenReturn(mock.statement);
        when(mock.resultSet.next()).thenReturn(true, false);
        when(mock.resultSet.getObject(1)).thenReturn(1);
        metadata.updateWorkflowTags("demo", 1, List.of("tag"));
        verify(mock.connection).prepareStatement(contains("JSON_MODIFY(json_data, '$.tags', JSON_QUERY(?))"));

        var index = new SqlServerIndexDAO(mock.dataSource, MAPPER, new SystemTaskRegistry(Set.of()));
        index.indexWorkflow(workflow("ss-1", "demo", WorkflowModel.Status.COMPLETED));
        verify(mock.connection).prepareStatement(contains("MERGE INTO workflow_index WITH (HOLDLOCK) AS stored"));
        verify(mock.statement, atLeastOnce()).setObject(eq(6), eq(true), eq(Types.BIT));
        index.searchWorkflows(new ExecutionSearch.WorkflowQuery(List.of("demo"), null, List.of("COMPLETED"),
                null, null, null, null, 1, 10));
        verify(mock.connection, times(2)).prepareStatement(contains("IN (SELECT value FROM OPENJSON(?))"));
        verify(mock.connection).prepareStatement(contains("OFFSET 0 ROWS FETCH NEXT 10 ROWS ONLY"));
        index.workflows(new ExecutionStatistics.Query(0, 1000, "demo", false, "avgDurationMs", true, 1, 10));
        verify(mock.connection, atLeastOnce()).prepareStatement(contains("AVG(CAST(s.duration_ms AS DECIMAL(28,4)))"));
        verify(mock.connection, atLeastOnce()).prepareStatement(contains("COUNT_BIG(*)"));

        var schedule = new SqlServerWorkflowScheduleDAO(mock.dataSource, MAPPER);
        schedule.findDue(Instant.now(), 5);
        verify(mock.connection).prepareStatement(contains("enabled = 1 AND next_run_at <= ? ORDER BY next_run_at, name OFFSET 0 ROWS FETCH NEXT 5 ROWS ONLY"));

        when(mock.statement.executeUpdate()).thenThrow(new SQLException("Violation of PRIMARY KEY", "23000", 2627));
        assertThrows(IllegalArgumentException.class, () -> schedule.create(sampleSchedule("ss-dup")));
    }

    private static AnnotationConfigApplicationContext createContext(Map<String, Object> properties) {
        var context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", properties));
        context.registerBean(DataSource.class, () -> mock(DataSource.class));
        context.registerBean(ObjectMapper.class, () -> MAPPER);
        context.registerBean(SystemTaskRegistry.class, () -> new SystemTaskRegistry(Set.of()));
        context.register(
                MySqlRepositoryConfiguration.class,
                PostgresRepositoryConfiguration.class,
                OracleRepositoryConfiguration.class,
                SqlServerRepositoryConfiguration.class,
                OpenGaussRepositoryConfiguration.class,
                KingbaseRepositoryConfiguration.class);
        context.refresh();
        return context;
    }

    private static MockJdbc mockJdbc() throws SQLException {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet resultSet = mock(ResultSet.class);
        lenient().when(dataSource.getConnection()).thenReturn(connection);
        lenient().when(connection.prepareStatement(anyString())).thenReturn(statement);
        lenient().when(statement.executeUpdate()).thenReturn(1);
        lenient().when(statement.executeQuery()).thenReturn(resultSet);
        return new MockJdbc(dataSource, connection, statement, resultSet);
    }

    private record MockJdbc(DataSource dataSource, Connection connection, PreparedStatement statement, ResultSet resultSet) {
    }

    private static WorkflowModel workflow(String id, String route, WorkflowModel.Status status) {
        var workflow = new WorkflowModel();
        workflow.setWorkflowId(id);
        workflow.setWorkflowDefinition(WorkflowDef.builder().route(route).name("工作流 " + route).version(1).build());
        workflow.setStatus(status);
        workflow.setStartTime(100);
        workflow.setEndTime(status.isTerminal() ? 200 : 0);
        workflow.setUpdateTime(300);
        return workflow;
    }

    private static TaskModel task(String id, String workflowId) {
        var task = new TaskModel();
        task.setTaskId(id);
        task.setWorkflowInstanceId(workflowId);
        task.setWorkflowType("demo");
        task.setTaskType("HTTP");
        task.setTaskDefName("HTTP");
        task.setReferenceTaskName("node");
        task.setStatus(TaskModel.Status.COMPLETED);
        task.setStartTime(100);
        task.setEndTime(150);
        task.setUpdateTime(200);
        return task;
    }

    private static WorkflowSchedule sampleSchedule(String name) {
        return new WorkflowSchedule(name, "定时任务", "0 * * * * *", "UTC", true,
                new StartWorkflowRequest("demo", 1, Map.of("k", "v")), Instant.parse("2026-11-10T00:00:00Z"));
    }
}
