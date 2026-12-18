package com.helianhealth.iflow.persistence.oracle.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.helianhealth.iflow.core.dao.ExecutionDAO;
import com.helianhealth.iflow.core.dao.IndexDAO;
import com.helianhealth.iflow.core.dao.MetadataDAO;
import com.helianhealth.iflow.core.execution.tasks.SystemTaskRegistry;
import com.helianhealth.iflow.persistence.common.util.PayloadTruncator;
import com.helianhealth.iflow.persistence.oracle.dao.OracleExecutionDAO;
import com.helianhealth.iflow.persistence.oracle.dao.OracleIndexDAO;
import com.helianhealth.iflow.persistence.oracle.dao.OracleMetadataDAO;
import com.helianhealth.iflow.persistence.oracle.dao.OracleWorkflowScheduleDAO;
import com.helianhealth.iflow.scheduler.dao.WorkflowScheduleDAO;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "iflow.repository", name = "type", havingValue = "oracle")
public class OracleRepositoryConfiguration {

    @Bean
    @ConditionalOnMissingBean(ExecutionDAO.class)
    public OracleExecutionDAO oracleExecutionDAO(
            DataSource dataSource,
            ObjectMapper objectMapper,
            IndexDAO indexDAO,
            @Value("${iflow.repository.execution-payload-max-chars:" + PayloadTruncator.MAX_CHARS + "}")
            int maxPayloadChars) {
        return new OracleExecutionDAO(dataSource, objectMapper, indexDAO, maxPayloadChars);
    }

    @Bean
    @ConditionalOnMissingBean(MetadataDAO.class)
    public OracleMetadataDAO oracleMetadataDAO(DataSource dataSource, ObjectMapper objectMapper) {
        return new OracleMetadataDAO(dataSource, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean(IndexDAO.class)
    public OracleIndexDAO oracleIndexDAO(
            DataSource dataSource,
            ObjectMapper objectMapper,
            ObjectProvider<SystemTaskRegistry> registryProvider) {
        return new OracleIndexDAO(dataSource, objectMapper, registryProvider);
    }

    @Bean
    @ConditionalOnProperty(name = {"iflow.enabled", "iflow.scheduler.enabled"}, havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(WorkflowScheduleDAO.class)
    public OracleWorkflowScheduleDAO oracleWorkflowScheduleDAO(DataSource dataSource, ObjectMapper objectMapper) {
        return new OracleWorkflowScheduleDAO(dataSource, objectMapper);
    }
}
