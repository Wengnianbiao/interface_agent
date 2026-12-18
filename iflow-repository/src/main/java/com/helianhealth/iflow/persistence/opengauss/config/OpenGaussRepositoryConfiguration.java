package com.helianhealth.iflow.persistence.opengauss.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.helianhealth.iflow.core.dao.ExecutionDAO;
import com.helianhealth.iflow.core.dao.IndexDAO;
import com.helianhealth.iflow.core.dao.MetadataDAO;
import com.helianhealth.iflow.core.execution.tasks.SystemTaskRegistry;
import com.helianhealth.iflow.persistence.common.util.PayloadTruncator;
import com.helianhealth.iflow.persistence.opengauss.dao.OpenGaussExecutionDAO;
import com.helianhealth.iflow.persistence.opengauss.dao.OpenGaussIndexDAO;
import com.helianhealth.iflow.persistence.opengauss.dao.OpenGaussMetadataDAO;
import com.helianhealth.iflow.persistence.opengauss.dao.OpenGaussWorkflowScheduleDAO;
import com.helianhealth.iflow.scheduler.dao.WorkflowScheduleDAO;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "iflow.repository", name = "type", havingValue = "opengauss")
public class OpenGaussRepositoryConfiguration {

    @Bean
    @ConditionalOnMissingBean(ExecutionDAO.class)
    public OpenGaussExecutionDAO openGaussExecutionDAO(
            DataSource dataSource,
            ObjectMapper objectMapper,
            IndexDAO indexDAO,
            @Value("${iflow.repository.execution-payload-max-chars:" + PayloadTruncator.MAX_CHARS + "}")
            int maxPayloadChars) {
        return new OpenGaussExecutionDAO(dataSource, objectMapper, indexDAO, maxPayloadChars);
    }

    @Bean
    @ConditionalOnMissingBean(MetadataDAO.class)
    public OpenGaussMetadataDAO openGaussMetadataDAO(DataSource dataSource, ObjectMapper objectMapper) {
        return new OpenGaussMetadataDAO(dataSource, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean(IndexDAO.class)
    public OpenGaussIndexDAO openGaussIndexDAO(
            DataSource dataSource,
            ObjectMapper objectMapper,
            ObjectProvider<SystemTaskRegistry> registryProvider) {
        return new OpenGaussIndexDAO(dataSource, objectMapper, registryProvider);
    }

    @Bean
    @ConditionalOnProperty(name = {"iflow.enabled", "iflow.scheduler.enabled"}, havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(WorkflowScheduleDAO.class)
    public OpenGaussWorkflowScheduleDAO openGaussWorkflowScheduleDAO(DataSource dataSource, ObjectMapper objectMapper) {
        return new OpenGaussWorkflowScheduleDAO(dataSource, objectMapper);
    }
}
