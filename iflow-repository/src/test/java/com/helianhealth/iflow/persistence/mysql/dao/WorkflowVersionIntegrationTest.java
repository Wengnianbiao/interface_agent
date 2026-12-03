package com.helianhealth.iflow.persistence.mysql.dao;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.helianhealth.iflow.common.domain.metadata.workflow.WorkflowDef;
import com.helianhealth.iflow.common.domain.metadata.workflow.WorkflowVersion;
import com.helianhealth.iflow.common.exception.WorkFlowConfigException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkflowVersionIntegrationTest {

    @Test
    void selectedVersionControlsLatestReadsAndRemainsIndependentOfOtherVersions() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE meta_workflow_def (
                        route VARCHAR(255) NOT NULL, version INT NOT NULL,
                        latest_version INT NOT NULL, json_data VARCHAR NOT NULL,
                        created_on TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        modified_on TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        PRIMARY KEY (route, version)
                    )
                    """);
        }
        var dao = new MySqlMetadataDAO(dataSource, new ObjectMapper());
        create(dao, "demo", 1);
        create(dao, "demo", 4);
        create(dao, "other", 2);
        long created = dao.getWorkflowDef("demo", 1).orElseThrow().getCreateTime();
        assertEquals(4, dao.getLatestWorkflowDef("demo").orElseThrow().getVersion());

        dao.setLatestWorkflowVersion("demo", 1);
        dao.setLatestWorkflowVersion("demo", 1);
        assertThrows(WorkFlowConfigException.class, () -> dao.setLatestWorkflowVersion("demo", 3));
        var selected = dao.getLatestWorkflowDef("demo").orElseThrow();
        assertEquals(1, selected.getVersion());
        assertEquals(created, selected.getCreateTime());
        assertEquals("版本 4", dao.getWorkflowDef("demo", 4).orElseThrow().getName());
        assertEquals(2, dao.getLatestWorkflowDef("other").orElseThrow().getVersion());
        var versions = dao.getWorkflowVersionDetails("demo");
        assertEquals(1, versions.stream().filter(WorkflowVersion::isLatest).findFirst().orElseThrow().getVersion());
        assertEquals(created, versions.getFirst().getCreateTime());
        assertEquals(1, dao.getAllLatest().stream().filter(def -> "demo".equals(def.getRoute())).findFirst().orElseThrow().getVersion());

        create(dao, "demo", 2);
        dao.removeWorkflowDef("demo", 2);
        assertEquals(1, dao.getLatestWorkflowDef("demo").orElseThrow().getVersion());
        dao.removeWorkflowDef("demo", 1);
        assertEquals(4, dao.getLatestWorkflowDef("demo").orElseThrow().getVersion());
        create(dao, "demo", 5);
        assertEquals(5, dao.getLatestWorkflowDef("demo").orElseThrow().getVersion());
        dao.removeWorkflowDef("demo", 5);
        assertEquals(4, dao.getLatestWorkflowDef("demo").orElseThrow().getVersion());
        dao.removeWorkflowDef("demo", 4);
        assertTrue(dao.getWorkflowVersionDetails("demo").isEmpty());
    }

    private void create(MySqlMetadataDAO dao, String route, int version) {
        dao.createWorkflowDef(WorkflowDef.builder().route(route).version(version).name("版本 " + version).build());
    }
}
