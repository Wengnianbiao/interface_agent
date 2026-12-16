-- 在业务数据库中执行。

IF OBJECT_ID(N'meta_workflow_def', N'U') IS NULL
CREATE TABLE meta_workflow_def (
    route NVARCHAR(255) NOT NULL,
    version INT DEFAULT 1 NOT NULL,
    latest_version INT DEFAULT 1 NOT NULL,
    json_data NVARCHAR(MAX) NOT NULL,
    created_on DATETIME2(3) DEFAULT CURRENT_TIMESTAMP NOT NULL,
    modified_on DATETIME2(3) DEFAULT CURRENT_TIMESTAMP NOT NULL,
    PRIMARY KEY (route, version)
);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_route' AND object_id = OBJECT_ID(N'meta_workflow_def'))
CREATE INDEX idx_route ON meta_workflow_def (route);

IF OBJECT_ID(N'workflow', N'U') IS NULL
CREATE TABLE workflow (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    created_on DATETIME2(3) DEFAULT CURRENT_TIMESTAMP NOT NULL,
    modified_on DATETIME2(3) DEFAULT CURRENT_TIMESTAMP NOT NULL,
    workflow_id NVARCHAR(255) NOT NULL,
    correlation_id NVARCHAR(255) NULL,
    json_data NVARCHAR(MAX) NOT NULL,
    CONSTRAINT uk_workflow_id UNIQUE NONCLUSTERED (workflow_id)
);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_correlation_id' AND object_id = OBJECT_ID(N'workflow'))
CREATE INDEX idx_correlation_id ON workflow (correlation_id);

IF OBJECT_ID(N'task', N'U') IS NULL
CREATE TABLE task (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    created_on DATETIME2(3) DEFAULT CURRENT_TIMESTAMP NOT NULL,
    modified_on DATETIME2(3) DEFAULT CURRENT_TIMESTAMP NOT NULL,
    task_id NVARCHAR(255) NOT NULL,
    json_data NVARCHAR(MAX) NOT NULL,
    CONSTRAINT uk_task_id UNIQUE NONCLUSTERED (task_id)
);

IF OBJECT_ID(N'task_scheduled', N'U') IS NULL
CREATE TABLE task_scheduled (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    created_on DATETIME2(3) DEFAULT CURRENT_TIMESTAMP NOT NULL,
    modified_on DATETIME2(3) DEFAULT CURRENT_TIMESTAMP NOT NULL,
    workflow_id NVARCHAR(255) NOT NULL,
    task_key NVARCHAR(512) NOT NULL,
    task_id NVARCHAR(255) NOT NULL,
    CONSTRAINT uk_wf_task_key UNIQUE NONCLUSTERED (workflow_id, task_key)
);

IF OBJECT_ID(N'workflow_to_task', N'U') IS NULL
CREATE TABLE workflow_to_task (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    created_on DATETIME2(3) DEFAULT CURRENT_TIMESTAMP NOT NULL,
    modified_on DATETIME2(3) DEFAULT CURRENT_TIMESTAMP NOT NULL,
    workflow_id NVARCHAR(255) NOT NULL,
    task_id NVARCHAR(255) NOT NULL,
    CONSTRAINT uk_wf_task UNIQUE NONCLUSTERED (workflow_id, task_id)
);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_workflow_id' AND object_id = OBJECT_ID(N'workflow_to_task'))
CREATE INDEX idx_workflow_id ON workflow_to_task (workflow_id);

IF OBJECT_ID(N'workflow_pending', N'U') IS NULL
CREATE TABLE workflow_pending (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    created_on DATETIME2(3) DEFAULT CURRENT_TIMESTAMP NOT NULL,
    modified_on DATETIME2(3) DEFAULT CURRENT_TIMESTAMP NOT NULL,
    workflow_type NVARCHAR(255) NOT NULL,
    workflow_id NVARCHAR(255) NOT NULL,
    CONSTRAINT uk_pending UNIQUE NONCLUSTERED (workflow_type, workflow_id)
);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_workflow_type' AND object_id = OBJECT_ID(N'workflow_pending'))
CREATE INDEX idx_workflow_type ON workflow_pending (workflow_type);

IF OBJECT_ID(N'task_in_progress', N'U') IS NULL
CREATE TABLE task_in_progress (
    id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    created_on DATETIME2(3) DEFAULT CURRENT_TIMESTAMP NOT NULL,
    modified_on DATETIME2(3) DEFAULT CURRENT_TIMESTAMP NOT NULL,
    task_def_name NVARCHAR(255) NOT NULL,
    task_id NVARCHAR(255) NOT NULL,
    workflow_id NVARCHAR(255) NOT NULL,
    in_progress_status BIT DEFAULT 0 NOT NULL,
    CONSTRAINT uk_task_def_task UNIQUE NONCLUSTERED (task_def_name, task_id)
);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_task_def_name' AND object_id = OBJECT_ID(N'task_in_progress'))
CREATE INDEX idx_task_def_name ON task_in_progress (task_def_name);

IF OBJECT_ID(N'workflow_index', N'U') IS NULL
CREATE TABLE workflow_index (
    workflow_id NVARCHAR(255) NOT NULL PRIMARY KEY,
    workflow_route NVARCHAR(255) NOT NULL,
    workflow_name NVARCHAR(MAX) NULL,
    workflow_version INT NOT NULL,
    correlation_id NVARCHAR(255) NULL,
    update_time BIGINT NOT NULL,
    reason_for_incompletion NVARCHAR(MAX) NULL,
    failed_task_id NVARCHAR(255) NULL,
    status NVARCHAR(64) NOT NULL,
    terminal BIT NOT NULL,
    successful BIT NOT NULL,
    start_time BIGINT NOT NULL,
    end_time BIGINT NOT NULL,
    duration_ms BIGINT NULL
);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_workflow_index_time' AND object_id = OBJECT_ID(N'workflow_index'))
CREATE INDEX idx_workflow_index_time ON workflow_index (start_time);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_workflow_index_route_time' AND object_id = OBJECT_ID(N'workflow_index'))
CREATE INDEX idx_workflow_index_route_time ON workflow_index (workflow_route, start_time);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_workflow_index_correlation' AND object_id = OBJECT_ID(N'workflow_index'))
CREATE INDEX idx_workflow_index_correlation ON workflow_index (correlation_id);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_workflow_index_status_time' AND object_id = OBJECT_ID(N'workflow_index'))
CREATE INDEX idx_workflow_index_status_time ON workflow_index (status, start_time);

IF OBJECT_ID(N'task_index', N'U') IS NULL
CREATE TABLE task_index (
    task_id NVARCHAR(255) NOT NULL PRIMARY KEY,
    workflow_id NVARCHAR(255) NOT NULL,
    workflow_route NVARCHAR(255) NOT NULL,
    node_ref NVARCHAR(512) NOT NULL,
    reference_task_name NVARCHAR(512) NOT NULL,
    task_name NVARCHAR(MAX) NULL,
    task_type NVARCHAR(255) NOT NULL,
    async_task BIT NULL,
    status NVARCHAR(64) NOT NULL,
    terminal BIT NOT NULL,
    successful BIT NOT NULL,
    retry_count INT NOT NULL,
    scheduled_time BIGINT NOT NULL,
    actual_start_time BIGINT NOT NULL,
    update_time BIGINT NOT NULL,
    start_time BIGINT NOT NULL,
    end_time BIGINT NOT NULL,
    duration_ms BIGINT NULL
);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_task_index_workflow' AND object_id = OBJECT_ID(N'task_index'))
CREATE INDEX idx_task_index_workflow ON task_index (workflow_id);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_task_index_time' AND object_id = OBJECT_ID(N'task_index'))
CREATE INDEX idx_task_index_time ON task_index (start_time);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_task_index_async_time' AND object_id = OBJECT_ID(N'task_index'))
CREATE INDEX idx_task_index_async_time ON task_index (async_task, start_time);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_task_index_route_time' AND object_id = OBJECT_ID(N'task_index'))
CREATE INDEX idx_task_index_route_time ON task_index (workflow_route, start_time);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_task_index_status_time' AND object_id = OBJECT_ID(N'task_index'))
CREATE INDEX idx_task_index_status_time ON task_index (status, start_time);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_task_index_type_time' AND object_id = OBJECT_ID(N'task_index'))
CREATE INDEX idx_task_index_type_time ON task_index (task_type, start_time);

IF OBJECT_ID(N'workflow_schedule', N'U') IS NULL
CREATE TABLE workflow_schedule (
    name NVARCHAR(255) NOT NULL,
    display_name NVARCHAR(255) NOT NULL,
    cron_expression NVARCHAR(255) NOT NULL,
    zone_id NVARCHAR(255) NOT NULL,
    enabled BIT NOT NULL,
    workflow_route NVARCHAR(255) NOT NULL,
    workflow_version INT NULL,
    input_json NVARCHAR(MAX) NOT NULL,
    next_run_at BIGINT NULL,
    PRIMARY KEY (name)
);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'idx_workflow_schedule_due' AND object_id = OBJECT_ID(N'workflow_schedule'))
CREATE INDEX idx_workflow_schedule_due ON workflow_schedule (enabled, next_run_at);
