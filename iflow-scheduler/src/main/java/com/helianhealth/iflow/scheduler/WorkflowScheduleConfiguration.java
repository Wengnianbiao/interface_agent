package com.helianhealth.iflow.scheduler;

import com.helianhealth.iflow.core.service.MetadataService;
import com.helianhealth.iflow.core.service.WorkflowExecutionService;
import com.helianhealth.iflow.scheduler.dao.WorkflowScheduleDAO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 定时触发配置。 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBean(WorkflowScheduleDAO.class)
@ConditionalOnProperty(name = {"iflow.enabled", "iflow.scheduler.enabled"}, havingValue = "true", matchIfMissing = true)
public class WorkflowScheduleConfiguration {

    @Bean
    public WorkflowScheduleService workflowScheduleService(
            WorkflowScheduleDAO scheduleDAO,
            MetadataService metadataService,
            WorkflowExecutionService workflowExecutionService) {
        return new WorkflowScheduleService(scheduleDAO, metadataService, workflowExecutionService);
    }

    @Bean
    public WorkflowScheduleRunner workflowScheduleRunner(
            ApplicationContext applicationContext,
            WorkflowScheduleDAO scheduleDAO,
            WorkflowScheduleService scheduleService) {
        return new WorkflowScheduleRunner(applicationContext, scheduleDAO, scheduleService);
    }
}
