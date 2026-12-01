package com.helianhealth.iflow.scheduler.dao;

import com.helianhealth.iflow.common.domain.metadata.workflow.WorkflowSchedule;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** 定时计划与触发游标的持久化契约。 */
public interface WorkflowScheduleDAO {

    WorkflowSchedule create(WorkflowSchedule schedule);

    Optional<WorkflowSchedule> findByName(String name);

    List<WorkflowSchedule> findAll();

    /** 按触发时间和名称排序，返回最多 limit 条已启用的到期计划。 */
    List<WorkflowSchedule> findDue(Instant now, int limit);

    /** 按当前名称和触发游标保存计划，条件不再匹配时返回空结果。 */
    Optional<WorkflowSchedule> update(WorkflowSchedule current, WorkflowSchedule replacement);

    void delete(String name);

    /** 原子推进游标。当前计划仍启用，且游标、Cron、时区、目标工作流和入参均匹配时返回 true。 */
    boolean advance(WorkflowSchedule current, Instant nextRunAt);
}
