package com.helianhealth.iflow.persistence.sqlserver.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.helianhealth.iflow.core.dao.ExecutionDAO;
import com.helianhealth.iflow.core.dao.IndexDAO;
import com.helianhealth.iflow.core.dao.MetadataDAO;
import com.helianhealth.iflow.core.execution.tasks.SystemTaskRegistry;
import com.helianhealth.iflow.persistence.common.util.PayloadTruncator;
import com.helianhealth.iflow.persistence.sqlserver.dao.SqlServerExecutionDAO;
import com.helianhealth.iflow.persistence.sqlserver.dao.SqlServerIndexDAO;
import com.helianhealth.iflow.persistence.sqlserver.dao.SqlServerMetadataDAO;
import com.helianhealth.iflow.persistence.sqlserver.dao.SqlServerWorkflowScheduleDAO;
import com.helianhealth.iflow.scheduler.dao.WorkflowScheduleDAO;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "iflow.repository", name = "type", havingValue = "sqlserver")
public class SqlServerRepositoryConfiguration {

    @Bean
    @ConditionalOnMissingBean(ExecutionDAO.class)
    public SqlServerExecutionDAO sqlServerExecutionDAO(
            DataSource dataSource,
            ObjectMapper objectMapper,
            IndexDAO indexDAO,
            @Value("${iflow.repository.execution-payload-max-chars:" + PayloadTruncator.MAX_CHARS + "}")
            int maxPayloadChars) {
        return new SqlServerExecutionDAO(dataSource, objectMapper, indexDAO, maxPayloadChars);
    }

    @Bean
    @ConditionalOnMissingBean(MetadataDAO.class)
    public SqlServerMetadataDAO sqlServerMetadataDAO(DataSource dataSource, ObjectMapper objectMapper) {
        return new SqlServerMetadataDAO(dataSource, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean(IndexDAO.class)
    public SqlServerIndexDAO sqlServerIndexDAO(
            DataSource dataSource,
            ObjectMapper objectMapper,
            ObjectProvider<SystemTaskRegistry> registryProvider) {
        return new SqlServerIndexDAO(dataSource, objectMapper, registryProvider);
    }

    @Bean
    @ConditionalOnProperty(name = {"iflow.enabled", "iflow.scheduler.enabled"}, havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(WorkflowScheduleDAO.class)
    public SqlServerWorkflowScheduleDAO sqlServerWorkflowScheduleDAO(DataSource dataSource, ObjectMapper objectMapper) {
        return new SqlServerWorkflowScheduleDAO(dataSource, objectMapper);
    }
}
