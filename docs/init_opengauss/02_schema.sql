-- openGauss 6.0+，在 PG 兼容模式下使用 gsql 执行。

CREATE TABLE IF NOT EXISTS meta_workflow_def (
    route VARCHAR(255) NOT NULL,
    version INT DEFAULT 1 NOT NULL,
    latest_version INT DEFAULT 1 NOT NULL,
    json_data TEXT NOT NULL,
    created_on TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    modified_on TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    PRIMARY KEY (route, version)
);

CREATE TABLE IF NOT EXISTS workflow (
    id BIGSERIAL PRIMARY KEY,
    created_on TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    modified_on TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    workflow_id VARCHAR(255) NOT NULL,
    correlation_id VARCHAR(255) NULL,
    json_data TEXT NOT NULL,
    CONSTRAINT uk_workflow_id UNIQUE (workflow_id)
);

CREATE TABLE IF NOT EXISTS task (
    id BIGSERIAL PRIMARY KEY,
    created_on TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    modified_on TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    task_id VARCHAR(255) NOT NULL,
    json_data TEXT NOT NULL,
    CONSTRAINT uk_task_id UNIQUE (task_id)
);

CREATE TABLE IF NOT EXISTS task_scheduled (
    id BIGSERIAL PRIMARY KEY,
    created_on TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    modified_on TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    workflow_id VARCHAR(255) NOT NULL,
    task_key VARCHAR(512) NOT NULL,
    task_id VARCHAR(255) NOT NULL,
    CONSTRAINT uk_wf_task_key UNIQUE (workflow_id, task_key)
);

CREATE TABLE IF NOT EXISTS workflow_to_task (
    id BIGSERIAL PRIMARY KEY,
    created_on TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    modified_on TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    workflow_id VARCHAR(255) NOT NULL,
    task_id VARCHAR(255) NOT NULL,
    CONSTRAINT uk_wf_task UNIQUE (workflow_id, task_id)
);

CREATE TABLE IF NOT EXISTS workflow_pending (
    id BIGSERIAL PRIMARY KEY,
    created_on TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    modified_on TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    workflow_type VARCHAR(255) NOT NULL,
    workflow_id VARCHAR(255) NOT NULL,
    CONSTRAINT uk_pending UNIQUE (workflow_type, workflow_id)
);

CREATE TABLE IF NOT EXISTS task_in_progress (
    id BIGSERIAL PRIMARY KEY,
    created_on TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    modified_on TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    task_def_name VARCHAR(255) NOT NULL,
    task_id VARCHAR(255) NOT NULL,
    workflow_id VARCHAR(255) NOT NULL,
    in_progress_status SMALLINT DEFAULT 0 NOT NULL,
    CONSTRAINT uk_task_def_task UNIQUE (task_def_name, task_id)
);

CREATE TABLE IF NOT EXISTS workflow_index (
    workflow_id VARCHAR(255) NOT NULL PRIMARY KEY,
    workflow_route VARCHAR(255) NOT NULL,
    workflow_name TEXT NULL,
    workflow_version INT NOT NULL,
    correlation_id VARCHAR(255) NULL,
    update_time BIGINT NOT NULL,
    reason_for_incompletion TEXT NULL,
    failed_task_id VARCHAR(255) NULL,
    status VARCHAR(64) NOT NULL,
    terminal BOOLEAN NOT NULL,
    successful BOOLEAN NOT NULL,
    start_time BIGINT NOT NULL,
    end_time BIGINT NOT NULL,
    duration_ms BIGINT NULL
);

CREATE TABLE IF NOT EXISTS task_index (
    task_id VARCHAR(255) NOT NULL PRIMARY KEY,
    workflow_id VARCHAR(255) NOT NULL,
    workflow_route VARCHAR(255) NOT NULL,
    node_ref VARCHAR(512) NOT NULL,
    reference_task_name VARCHAR(512) NOT NULL,
    task_name TEXT NULL,
    task_type VARCHAR(255) NOT NULL,
    async_task BOOLEAN NULL,
    status VARCHAR(64) NOT NULL,
    terminal BOOLEAN NOT NULL,
    successful BOOLEAN NOT NULL,
    retry_count INT NOT NULL,
    scheduled_time BIGINT NOT NULL,
    actual_start_time BIGINT NOT NULL,
    update_time BIGINT NOT NULL,
    start_time BIGINT NOT NULL,
    end_time BIGINT NOT NULL,
    duration_ms BIGINT NULL
);

CREATE TABLE IF NOT EXISTS workflow_schedule (
    name VARCHAR(255) NOT NULL,
    display_name VARCHAR(255) NOT NULL,
    cron_expression VARCHAR(255) NOT NULL,
    zone_id VARCHAR(255) NOT NULL,
    enabled BOOLEAN NOT NULL,
    workflow_route VARCHAR(255) NOT NULL,
    workflow_version INT NULL,
    input_json TEXT NOT NULL,
    next_run_at BIGINT NULL,
    PRIMARY KEY (name)
);

-- openGauss 6 的 CREATE INDEX 不接受 IF NOT EXISTS。
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_route') THEN
        CREATE INDEX idx_route ON meta_workflow_def (route);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_correlation_id') THEN
        CREATE INDEX idx_correlation_id ON workflow (correlation_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_workflow_id') THEN
        CREATE INDEX idx_workflow_id ON workflow_to_task (workflow_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_workflow_type') THEN
        CREATE INDEX idx_workflow_type ON workflow_pending (workflow_type);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_task_def_name') THEN
        CREATE INDEX idx_task_def_name ON task_in_progress (task_def_name);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_workflow_index_time') THEN
        CREATE INDEX idx_workflow_index_time ON workflow_index (start_time);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_workflow_index_route_time') THEN
        CREATE INDEX idx_workflow_index_route_time ON workflow_index (workflow_route, start_time);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_workflow_index_correlation') THEN
        CREATE INDEX idx_workflow_index_correlation ON workflow_index (correlation_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_workflow_index_status_time') THEN
        CREATE INDEX idx_workflow_index_status_time ON workflow_index (status, start_time);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_task_index_workflow') THEN
        CREATE INDEX idx_task_index_workflow ON task_index (workflow_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_task_index_time') THEN
        CREATE INDEX idx_task_index_time ON task_index (start_time);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_task_index_async_time') THEN
        CREATE INDEX idx_task_index_async_time ON task_index (async_task, start_time);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_task_index_route_time') THEN
        CREATE INDEX idx_task_index_route_time ON task_index (workflow_route, start_time);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_task_index_status_time') THEN
        CREATE INDEX idx_task_index_status_time ON task_index (status, start_time);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_task_index_type_time') THEN
        CREATE INDEX idx_task_index_type_time ON task_index (task_type, start_time);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = current_schema() AND indexname = 'idx_workflow_schedule_due') THEN
        CREATE INDEX idx_workflow_schedule_due ON workflow_schedule (enabled, next_run_at);
    END IF;
END;
$$;
