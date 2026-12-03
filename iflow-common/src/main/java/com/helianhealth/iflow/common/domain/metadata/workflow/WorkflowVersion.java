package com.helianhealth.iflow.common.domain.metadata.workflow;

public final class WorkflowVersion {
    private final int version;
    private final Long createTime;
    private final boolean latest;

    public WorkflowVersion(int version, Long createTime, boolean latest) {
        this.version = version;
        this.createTime = createTime;
        this.latest = latest;
    }

    public int getVersion() {
        return version;
    }

    public Long getCreateTime() {
        return createTime;
    }

    public boolean isLatest() {
        return latest;
    }
}
