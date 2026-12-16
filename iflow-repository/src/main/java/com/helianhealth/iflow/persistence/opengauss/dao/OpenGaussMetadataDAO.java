package com.helianhealth.iflow.persistence.opengauss.dao;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.helianhealth.iflow.common.domain.metadata.workflow.WorkflowDef;
import com.helianhealth.iflow.common.domain.metadata.workflow.WorkflowTask;
import com.helianhealth.iflow.common.domain.metadata.workflow.WorkflowVersion;
import com.helianhealth.iflow.common.exception.WorkFlowConfigException;
import com.helianhealth.iflow.common.exception.WorkFlowErrorCode;
import com.helianhealth.iflow.core.dao.MetadataDAO;
import com.helianhealth.iflow.persistence.common.jdbc.JdbcBaseDAO;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * openGauss {@link MetadataDAO}（WorkflowDef CRUD）。
 */
public class OpenGaussMetadataDAO extends JdbcBaseDAO implements MetadataDAO {

    private static final String SELECT_VERSIONS =
            "SELECT version, created_on, CASE WHEN version = latest_version THEN 1 ELSE 0 END AS is_latest "
                    + "FROM meta_workflow_def";
    private static final String ROUTE_VERSIONS = " WHERE route = ? ORDER BY version";

    public OpenGaussMetadataDAO(DataSource dataSource, ObjectMapper objectMapper) {
        super(objectMapper, dataSource);
    }

    @Override
    public void createWorkflowDef(WorkflowDef def) {
        validate(def);
        withTransaction(
                tx -> {
                    var versions = lockVersions(tx, def.getRoute());
                    if (versions.stream().anyMatch(item -> item.getVersion() == def.getVersion())) {
                        throw new WorkFlowConfigException(
                                WorkFlowErrorCode.REPOSITORY_SAVE_ERROR,
                                "工作流定义已存在: " + def.key());
                    }
                    boolean becomesLatest = versions.isEmpty() || def.getVersion() > versions.getLast().getVersion();
                    int latestVersion = becomesLatest ? def.getVersion() : versions.stream()
                            .filter(WorkflowVersion::isLatest).findFirst().orElseThrow().getVersion();
                    insertWorkflowDef(tx, def, latestVersion);
                    if (becomesLatest && !versions.isEmpty()) {
                        updateLatestVersion(tx, def.getRoute(), latestVersion);
                    }
                });
    }

    @Override
    public void updateWorkflowDef(WorkflowDef def) {
        validate(def);
        withTransaction(tx -> {
            if (!workflowExists(tx, def.getRoute(), def.getVersion())) {
                throw new WorkFlowConfigException(
                        WorkFlowErrorCode.WORKFLOW_NOT_FOUND, "工作流定义不存在: " + def.key());
            }
            final String sql = "UPDATE meta_workflow_def "
                    + "SET json_data = ?, modified_on = CURRENT_TIMESTAMP "
                    + "WHERE route = ? AND version = ?";
            execute(tx, sql, q -> {
                if (q.addJsonParameter(def).addParameter(def.getRoute())
                        .addParameter(def.getVersion()).executeUpdate() == 0) {
                    throw new WorkFlowConfigException(
                            WorkFlowErrorCode.WORKFLOW_NOT_FOUND, "工作流定义不存在: " + def.key());
                }
            });
        });
    }

    @Override
    public Optional<WorkflowDef> getWorkflowDef(String route, int version) {
        final String sql =
                "SELECT json_data, created_on, modified_on "
                        + "FROM meta_workflow_def WHERE route = ? AND version = ?";
        return Optional.ofNullable(
                queryWithTransaction(
                        sql,
                        q -> q.addParameter(route)
                                .addParameter(version)
                                .executeAndFetch(rs -> rs.next() ? readWorkflowDef(rs) : null)));
    }

    @Override
    public void updateWorkflowTags(String route, int version, List<String> tags) {
        final String sql = "UPDATE meta_workflow_def "
                + "SET json_data = CAST(jsonb_set(CAST(json_data AS jsonb), '{tags}', CAST(? AS jsonb), true) AS text), "
                + "modified_on = CURRENT_TIMESTAMP WHERE route = ? AND version = ?";
        withTransaction(tx -> {
            if (!workflowExists(tx, route, version)) {
                throw new WorkFlowConfigException(
                        WorkFlowErrorCode.WORKFLOW_NOT_FOUND,
                        "工作流定义不存在: " + WorkflowDef.getKey(route, version));
            }
            execute(tx, sql, q -> q.addJsonParameter(WorkflowDef.normalizeTags(tags))
                    .addParameter(route).addParameter(version).executeUpdate());
        });
    }

    @Override
    public Optional<WorkflowDef> getLatestWorkflowDef(String route) {
        final String sql =
                "SELECT json_data, created_on, modified_on "
                        + "FROM meta_workflow_def WHERE route = ? AND version = latest_version";
        return Optional.ofNullable(
                queryWithTransaction(
                        sql,
                        q -> q.addParameter(route)
                                .executeAndFetch(rs -> rs.next() ? readWorkflowDef(rs) : null)));
    }

    @Override
    public void setLatestWorkflowVersion(String route, int version) {
        withTransaction(tx -> {
            var target = lockVersions(tx, route).stream().filter(item -> item.getVersion() == version).findFirst()
                    .orElseThrow(() -> new WorkFlowConfigException(WorkFlowErrorCode.WORKFLOW_NOT_FOUND,
                            "工作流定义不存在: " + WorkflowDef.getKey(route, version)));
            if (!target.isLatest()) {
                updateLatestVersion(tx, route, version);
            }
        });
    }

    @Override
    public List<WorkflowVersion> getWorkflowVersionDetails(String route) {
        return queryWithTransaction(SELECT_VERSIONS + ROUTE_VERSIONS, q -> q.addParameter(route).executeAndFetch(this::readVersions));
    }

    @Override
    public List<WorkflowDef> getAllVersions(String route) {
        final String sql =
                "SELECT json_data, created_on, modified_on "
                        + "FROM meta_workflow_def WHERE route = ? ORDER BY version";
        return queryWithTransaction(
                sql, q -> q.addParameter(route).executeAndFetch(this::readWorkflowDefs));
    }

    @Override
    public List<WorkflowDef> getAllLatest() {
        final String sql =
                "SELECT json_data, created_on, modified_on "
                        + "FROM meta_workflow_def WHERE version = latest_version ORDER BY route";
        return queryWithTransaction(
                sql, q -> q.executeAndFetch(this::readWorkflowDefs));
    }

    @Override
    public void removeWorkflowDef(String route, int version) {
        final String deleteSql =
                "DELETE FROM meta_workflow_def WHERE route = ? AND version = ?";
        withTransaction(
                tx -> {
                    var versions = lockVersions(tx, route);
                    execute(
                            tx,
                            deleteSql,
                            q -> {
                                if (!q.addParameter(route).addParameter(version).executeDelete()) {
                                    throw new WorkFlowConfigException(
                                            WorkFlowErrorCode.WORKFLOW_NOT_FOUND,
                                            "工作流定义不存在: "
                                                    + WorkflowDef.getKey(route, version));
                                }
                            });
                    boolean wasLatest = versions.stream().anyMatch(item -> item.getVersion() == version && item.isLatest());
                    if (wasLatest && versions.size() > 1) {
                        int remainingIndex = versions.size() - 1;
                        if (versions.get(remainingIndex).getVersion() == version) {
                            remainingIndex--;
                        }
                        updateLatestVersion(tx, route, versions.get(remainingIndex).getVersion());
                    }
                });
    }

    private List<WorkflowVersion> lockVersions(Connection tx, String route) {
        // 首次创建时还没有可锁的行。事务锁保护同一路由从读取版本到更新默认版本的全过程。
        execute(tx, "SELECT pg_advisory_xact_lock(?, ?)", q -> q
                .addParameter("meta_workflow_def".hashCode()).addParameter(Objects.hashCode(route)).executeScalar());
        String sql = SELECT_VERSIONS + ROUTE_VERSIONS + " FOR UPDATE";
        return query(tx, sql, q -> q.addParameter(route).executeAndFetch(this::readVersions));
    }

    private List<WorkflowVersion> readVersions(ResultSet rs) throws SQLException {
        List<WorkflowVersion> versions = new ArrayList<>();
        while (rs.next()) {
            Timestamp createdOn = rs.getTimestamp("created_on");
            versions.add(new WorkflowVersion(rs.getInt("version"), createdOn == null ? null : createdOn.getTime(),
                    rs.getBoolean("is_latest")));
        }
        return versions;
    }

    private List<WorkflowDef> readWorkflowDefs(ResultSet rs) throws SQLException {
        List<WorkflowDef> definitions = new ArrayList<>();
        while (rs.next()) {
            definitions.add(readWorkflowDef(rs));
        }
        return definitions;
    }

    private WorkflowDef readWorkflowDef(ResultSet rs) throws SQLException {
        WorkflowDef definition = readValue(rs.getString("json_data"), WorkflowDef.class);
        Timestamp createdOn = rs.getTimestamp("created_on");
        Timestamp modifiedOn = rs.getTimestamp("modified_on");
        definition.setCreateTime(createdOn == null ? null : createdOn.getTime());
        definition.setUpdateTime(modifiedOn == null ? null : modifiedOn.getTime());
        return definition;
    }

    private boolean workflowExists(Connection connection, String route, int version) {
        final String sql =
                "SELECT COUNT(*) FROM meta_workflow_def WHERE route = ? AND version = ?";
        return query(
                connection,
                sql,
                q -> q.addParameter(route).addParameter(version).exists());
    }

    private void updateLatestVersion(Connection tx, String route, int version) {
        final String sql = "UPDATE meta_workflow_def SET latest_version = ? WHERE route = ?";
        execute(
                tx,
                sql,
                q -> q.addParameter(version).addParameter(route).executeUpdate());
    }

    private void insertWorkflowDef(Connection tx, WorkflowDef def, int latestVersion) {
        final String sql =
                "INSERT INTO meta_workflow_def (route, version, json_data, latest_version) VALUES (?, ?, ?, ?)";
        execute(tx, sql, q -> q.addParameter(def.getRoute())
                .addParameter(def.getVersion()).addJsonParameter(def).addParameter(latestVersion).executeUpdate());
    }

    private void validate(WorkflowDef def) {
        if (def == null || def.getRoute() == null || def.getRoute().trim().isEmpty()) {
            throw new WorkFlowConfigException(
                    WorkFlowErrorCode.REPOSITORY_SAVE_ERROR, "工作流定义 route 不能为空");
        }
        def.setRoute(def.getRoute().trim());
        if (!WorkflowDef.isValidRoute(def.getRoute())) {
            throw new WorkFlowConfigException(
                    WorkFlowErrorCode.REPOSITORY_SAVE_ERROR,
                    "工作流定义 route 格式非法（字母或数字开头，仅含 A-Za-z0-9._/-）: "
                            + def.getRoute());
        }
        if (def.getName() == null || def.getName().isBlank()) {
            throw new WorkFlowConfigException(
                    WorkFlowErrorCode.REPOSITORY_SAVE_ERROR, "工作流名称 name 不能为空");
        }
        def.setName(def.getName().trim());
        def.setTags(WorkflowDef.normalizeTags(def.getTags()));
        if (def.getTimeoutSeconds() < 0) {
            throw new WorkFlowConfigException(
                    WorkFlowErrorCode.REPOSITORY_SAVE_ERROR, "timeoutSeconds 必须是非负整数秒");
        }
        if (def.getTimeoutPolicy() == null) {
            def.setTimeoutPolicy(WorkflowDef.TimeoutPolicy.TIME_OUT_WF);
        }
        for (WorkflowTask task : def.collectTasks()) {
            validateTaskPolicyNumber(task, "retryCount", task.getRetryCount());
            validateTaskPolicyNumber(task, "retryDelaySeconds", task.getRetryDelaySeconds());
            validateTaskPolicyNumber(task, "startDelay", task.getStartDelay());
        }
        if (def.getVersion() <= 0) {
            throw new WorkFlowConfigException(
                    WorkFlowErrorCode.REPOSITORY_SAVE_ERROR,
                    "工作流定义 version 必须为正整数: " + def.getRoute());
        }
    }

    private void validateTaskPolicyNumber(WorkflowTask task, String field, Integer value) {
        if (value != null && value < 0) {
            throw new WorkFlowConfigException(
                    WorkFlowErrorCode.REPOSITORY_SAVE_ERROR,
                    "任务 " + task.getTaskReferenceName() + " 的 " + field + " 必须是非负整数");
        }
    }
}
