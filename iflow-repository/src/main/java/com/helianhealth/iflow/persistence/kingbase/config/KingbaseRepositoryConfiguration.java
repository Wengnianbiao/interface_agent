package com.helianhealth.iflow.persistence.kingbase.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.helianhealth.iflow.core.dao.ExecutionDAO;
import com.helianhealth.iflow.core.dao.IndexDAO;
import com.helianhealth.iflow.core.dao.MetadataDAO;
import com.helianhealth.iflow.core.execution.tasks.SystemTaskRegistry;
import com.helianhealth.iflow.persistence.common.util.PayloadTruncator;
import com.helianhealth.iflow.persistence.kingbase.dao.KingbaseExecutionDAO;
import com.helianhealth.iflow.persistence.kingbase.dao.KingbaseIndexDAO;
import com.helianhealth.iflow.persistence.kingbase.dao.KingbaseMetadataDAO;
import com.helianhealth.iflow.persistence.kingbase.dao.KingbaseWorkflowScheduleDAO;
import com.helianhealth.iflow.scheduler.dao.WorkflowScheduleDAO;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "iflow.repository", name = "type", havingValue = "kingbase")
public class KingbaseRepositoryConfiguration {

    @Bean
    @ConditionalOnMissingBean(ExecutionDAO.class)
    public KingbaseExecutionDAO kingbaseExecutionDAO(
            DataSource dataSource,
            ObjectMapper objectMapper,
            IndexDAO indexDAO,
            @Value("${iflow.repository.execution-payload-max-chars:" + PayloadTruncator.MAX_CHARS + "}")
            int maxPayloadChars) {
        return new KingbaseExecutionDAO(dataSource, objectMapper, indexDAO, maxPayloadChars);
    }

    @Bean
    @ConditionalOnMissingBean(MetadataDAO.class)
    public KingbaseMetadataDAO kingbaseMetadataDAO(DataSource dataSource, ObjectMapper objectMapper) {
        return new KingbaseMetadataDAO(dataSource, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean(IndexDAO.class)
    public KingbaseIndexDAO kingbaseIndexDAO(
            DataSource dataSource,
            ObjectMapper objectMapper,
            ObjectProvider<SystemTaskRegistry> registryProvider) {
        return new KingbaseIndexDAO(dataSource, objectMapper, registryProvider);
    }

    @Bean
    @ConditionalOnProperty(name = {"iflow.enabled", "iflow.scheduler.enabled"}, havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(WorkflowScheduleDAO.class)
    public KingbaseWorkflowScheduleDAO kingbaseWorkflowScheduleDAO(DataSource dataSource, ObjectMapper objectMapper) {
        return new KingbaseWorkflowScheduleDAO(dataSource, objectMapper);
    }
}
