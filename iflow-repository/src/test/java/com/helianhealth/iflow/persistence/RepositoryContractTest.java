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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** 对已执行对应建表脚本的独立测试库运行。 */
@EnabledIfEnvironmentVariable(named = "IFLOW_TEST_JDBC_URL", matches = ".+")
class RepositoryContractTest {
    private final String id = UUID.randomUUID().toString();
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private String repositoryType;

    @BeforeEach
    void connect() {
        repositoryType = System.getenv("IFLOW_TEST_REPOSITORY_TYPE");
        assertNotNull(repositoryType, "IFLOW_TEST_REPOSITORY_TYPE must be set");
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test",
                Map.of("iflow.repository.type", repositoryType)));
        context.registerBean(DataSource.class, () -> new DriverManagerDataSource(System.getenv("IFLOW_TEST_JDBC_URL"),
                System.getenv("IFLOW_TEST_JDBC_USER"), System.getenv("IFLOW_TEST_JDBC_PASSWORD")));
        context.registerBean(ObjectMapper.class, () -> new ObjectMapper());
        context.registerBean(SystemTaskRegistry.class, () -> new SystemTaskRegistry(Set.of()));
        context.register(
                MySqlRepositoryConfiguration.class,
                PostgresRepositoryConfiguration.class,
                OracleRepositoryConfiguration.class,
                SqlServerRepositoryConfiguration.class,
                OpenGaussRepositoryConfiguration.class,
                KingbaseRepositoryConfiguration.class);
        context.refresh();
    }

    @AfterEach
    void close() {
        context.close();
    }

    @Test
    void wiresExpectedDaoImplementationsForConfiguredRepositoryType() {
        ExecutionDAO executionDAO = context.getBean(ExecutionDAO.class);
        MetadataDAO metadataDAO = context.getBean(MetadataDAO.class);
        IndexDAO indexDAO = context.getBean(IndexDAO.class);
        WorkflowScheduleDAO scheduleDAO = context.getBean(WorkflowScheduleDAO.class);
        switch (repositoryType.toLowerCase(Locale.ROOT)) {
            case "mysql" -> {
                assertInstanceOf(MySqlExecutionDAO.class, executionDAO);
                assertInstanceOf(MySqlMetadataDAO.class, metadataDAO);
                assertInstanceOf(MySqlIndexDAO.class, indexDAO);
                assertInstanceOf(MySqlWorkflowScheduleDAO.class, scheduleDAO);
            }
            case "postgres", "postgresql" -> {
                assertInstanceOf(PostgresExecutionDAO.class, executionDAO);
                assertInstanceOf(PostgresMetadataDAO.class, metadataDAO);
                assertInstanceOf(PostgresIndexDAO.class, indexDAO);
                assertInstanceOf(PostgresWorkflowScheduleDAO.class, scheduleDAO);
            }
            case "oracle" -> {
                assertInstanceOf(OracleExecutionDAO.class, executionDAO);
                assertInstanceOf(OracleMetadataDAO.class, metadataDAO);
                assertInstanceOf(OracleIndexDAO.class, indexDAO);
                assertInstanceOf(OracleWorkflowScheduleDAO.class, scheduleDAO);
            }
            case "sqlserver" -> {
                assertInstanceOf(SqlServerExecutionDAO.class, executionDAO);
                assertInstanceOf(SqlServerMetadataDAO.class, metadataDAO);
                assertInstanceOf(SqlServerIndexDAO.class, indexDAO);
                assertInstanceOf(SqlServerWorkflowScheduleDAO.class, scheduleDAO);
            }
            case "opengauss" -> {
                assertInstanceOf(OpenGaussExecutionDAO.class, executionDAO);
                assertInstanceOf(OpenGaussMetadataDAO.class, metadataDAO);
                assertInstanceOf(OpenGaussIndexDAO.class, indexDAO);
                assertInstanceOf(OpenGaussWorkflowScheduleDAO.class, scheduleDAO);
            }
            case "kingbase" -> {
                assertInstanceOf(KingbaseExecutionDAO.class, executionDAO);
                assertInstanceOf(KingbaseMetadataDAO.class, metadataDAO);
                assertInstanceOf(KingbaseIndexDAO.class, indexDAO);
                assertInstanceOf(KingbaseWorkflowScheduleDAO.class, scheduleDAO);
            }
            default -> fail("Unsupported repository type: " + repositoryType);
        }
    }

    @Test
    void concurrentVersionsAndTagEditsPreserveDefinition() throws Exception {
        var dao = context.getBean(MetadataDAO.class);
        String description = "版本说明".repeat(3000);
        WorkflowDef first = WorkflowDef.builder().route(id).version(1).name("一").description(description).build();
        WorkflowDef second = WorkflowDef.builder().route(id).version(2).name("二").build();
        var start = new CountDownLatch(1);
        try (var threads = Executors.newFixedThreadPool(2)) {
            var a = threads.submit(() -> { start.await(); dao.createWorkflowDef(first); return null; });
            var b = threads.submit(() -> { start.await(); dao.createWorkflowDef(second); return null; });
            start.countDown();
            a.get(15, TimeUnit.SECONDS);
            b.get(15, TimeUnit.SECONDS);
        }
        assertEquals(2, dao.getLatestWorkflowDef(id).orElseThrow().getVersion());
        dao.setLatestWorkflowVersion(id, 1);
        dao.updateWorkflowTags(id, 1, List.of(" 测试 ", "测试", "SQL"));
        WorkflowDef selected = dao.getLatestWorkflowDef(id).orElseThrow();
        assertEquals(List.of("测试", "SQL"), selected.getTags());
        assertEquals(description, selected.getDescription());
        dao.removeWorkflowDef(id, 1);
        assertEquals(2, dao.getLatestWorkflowDef(id).orElseThrow().getVersion());
        dao.removeWorkflowDef(id, 2);
    }

    @Test
    void executionAndIndexJoinTheSameHostTransaction() {
        var execution = context.getBean(ExecutionDAO.class);
        var index = context.getBean(IndexDAO.class);
        var workflow = new WorkflowModel();
        workflow.setWorkflowId(id);
        workflow.setWorkflowDefinition(WorkflowDef.builder().route(id).version(1).name("回滚").build());
        workflow.setStatus(WorkflowModel.Status.RUNNING);
        var search = new ExecutionSearch.WorkflowQuery(List.of(id), null, List.of(), null, null, null, null, 1, 1);
        var transaction = new TransactionTemplate(new DataSourceTransactionManager(context.getBean(DataSource.class)));
        transaction.executeWithoutResult(status -> {
            execution.createWorkflow(workflow);
            assertNotNull(execution.getWorkflow(id));
            assertEquals(1, index.searchWorkflows(search).getTotal());
            status.setRollbackOnly();
        });
        assertNull(execution.getWorkflow(id));
        assertEquals(0, index.searchWorkflows(search).getTotal());
        assertTrue(execution.getRunningWorkflowIds(id, 1).isEmpty());
    }

    @Test
    void indexesAndDeduplicatesExecutionWrites() {
        var execution = context.getBean(ExecutionDAO.class);
        var index = context.getBean(IndexDAO.class);
        var workflow = new WorkflowModel();
        workflow.setWorkflowId(id);
        String name = "工作流".repeat(1800);
        workflow.setWorkflowDefinition(WorkflowDef.builder().route(id).version(1).name(name).build());
        workflow.setStatus(WorkflowModel.Status.RUNNING);
        execution.createWorkflow(workflow);
        execution.updateWorkflow(workflow);
        assertEquals(List.of(id), execution.getRunningWorkflowIds(id, 1));

        var task = new TaskModel();
        task.setTaskId(id);
        task.setWorkflowInstanceId(id);
        task.setWorkflowType(id);
        task.setTaskType("TEST");
        task.setTaskDefName("节点");
        task.setReferenceTaskName("node");
        task.setStatus(TaskModel.Status.IN_PROGRESS);
        assertEquals(1, execution.createTasks(List.of(task)).size());
        assertTrue(execution.createTasks(List.of(task)).isEmpty());
        assertEquals(1, execution.getTasks(List.of(id)).size());
        task.setStatus(TaskModel.Status.COMPLETED);
        execution.updateTask(task);
        workflow.setStatus(WorkflowModel.Status.COMPLETED);
        execution.updateWorkflow(workflow);
        workflow.setStatus(WorkflowModel.Status.RUNNING);
        workflow.setUpdateTime(1);
        index.indexWorkflow(workflow);
        var filter = new ExecutionStatistics.Query(0, Long.MAX_VALUE, id, false, "avgDurationMs", true, 1, 1);
        assertEquals(name, index.workflows(filter).rows().getFirst().workflowName());
        assertEquals(1, index.workflows(filter).summary().successCount());
        assertEquals(1, index.tasks(filter).summary().successCount());
        assertEquals(id, index.taskInstances(filter, "node", "TEST").rows().getFirst().taskId());
        var taskSearch = new ExecutionSearch.TaskQuery(List.of(id), id, null, null, "node", "TEST",
                List.of("COMPLETED"), false, null, null, 1, 1);
        var summary = index.searchTasks(taskSearch).getRows().getFirst();
        assertEquals(name, summary.workflowName());
        assertNull(summary.async());
        assertEquals(1, index.overview(new ExecutionStatistics.OverviewQuery(
                workflow.getStartTime() - 1, workflow.getEndTime() + 1, id, "UTC")).getWorkflows().totalCount());
        var search = new ExecutionSearch.WorkflowQuery(List.of(id), null, List.of("COMPLETED"), null, null, null, null, 2, 1);
        assertEquals(1, index.searchWorkflows(search).getTotal());
        assertTrue(index.searchWorkflows(search).getRows().isEmpty());
        execution.removeWorkflow(id);
        assertEquals(0, index.tasks(filter).total());
        assertEquals(0, index.workflows(filter).total());
    }

    @Test
    void onlyOneWorkerAdvancesDueSchedule() throws Exception {
        var schedules = context.getBean(WorkflowScheduleDAO.class);
        Instant due = Instant.parse("2020-01-01T00:00:00Z");
        var request = new StartWorkflowRequest(id, null, Map.of("input", "参数".repeat(4000)));
        var schedule = new WorkflowSchedule(id, "定时", "0 * * * * *", "UTC", true, request, due);
        schedules.create(schedule);
        assertThrows(IllegalArgumentException.class, () -> schedules.create(schedule));
        var loaded = schedules.findByName(id).orElseThrow();
        assertEquals(request, loaded.getStartWorkflowRequest());
        assertTrue(schedules.findDue(due, 100).stream().anyMatch(s -> s.getName().equals(id)));
        var start = new CountDownLatch(1);
        try (var threads = Executors.newFixedThreadPool(2)) {
            var a = threads.submit(() -> { start.await(); return schedules.advance(loaded, due.plusSeconds(60)); });
            var b = threads.submit(() -> { start.await(); return schedules.advance(loaded, due.plusSeconds(60)); });
            start.countDown();
            assertNotEquals(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS));
        }
        assertTrue(schedules.update(loaded, schedule).isEmpty());
        var claimed = schedules.findByName(id).orElseThrow();
        var noInput = new WorkflowSchedule(id, "无入参", "0 * * * * *", "UTC", true,
                new StartWorkflowRequest(id, null, null), claimed.getNextRunAt());
        schedules.update(claimed, noInput).orElseThrow();
        assertFalse(schedules.advance(claimed, due.plusSeconds(120)));
        assertTrue(schedules.advance(schedules.findByName(id).orElseThrow(), due.plusSeconds(120)));
        schedules.delete(id);
    }
}
