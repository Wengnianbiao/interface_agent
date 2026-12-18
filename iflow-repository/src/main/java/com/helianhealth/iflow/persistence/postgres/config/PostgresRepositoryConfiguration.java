package com.helianhealth.iflow.persistence.postgres.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.helianhealth.iflow.core.dao.ExecutionDAO;
import com.helianhealth.iflow.core.dao.IndexDAO;
import com.helianhealth.iflow.core.dao.MetadataDAO;
import com.helianhealth.iflow.core.execution.tasks.SystemTaskRegistry;
import com.helianhealth.iflow.persistence.common.util.PayloadTruncator;
import com.helianhealth.iflow.persistence.postgres.dao.PostgresExecutionDAO;
import com.helianhealth.iflow.persistence.postgres.dao.PostgresIndexDAO;
import com.helianhealth.iflow.persistence.postgres.dao.PostgresMetadataDAO;
import com.helianhealth.iflow.persistence.postgres.dao.PostgresWorkflowScheduleDAO;
import com.helianhealth.iflow.scheduler.dao.WorkflowScheduleDAO;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

@Configuration(proxyBeanMethods = false)
@Conditional(PostgresRepositoryConfiguration.OnPostgresRepository.class)
public class PostgresRepositoryConfiguration {

    static class OnPostgresRepository extends AnyNestedCondition {

        OnPostgresRepository() {
            super(ConfigurationPhase.PARSE_CONFIGURATION);
        }

        @ConditionalOnProperty(prefix = "iflow.repository", name = "type", havingValue = "postgres")
        static class Postgres {
        }

        @ConditionalOnProperty(prefix = "iflow.repository", name = "type", havingValue = "postgresql")
        static class Postgresql {
        }
    }

    @Bean
    @ConditionalOnMissingBean(ExecutionDAO.class)
    public PostgresExecutionDAO postgresExecutionDAO(
            DataSource dataSource,
            ObjectMapper objectMapper,
            IndexDAO indexDAO,
            @Value("${iflow.repository.execution-payload-max-chars:" + PayloadTruncator.MAX_CHARS + "}")
            int maxPayloadChars) {
        return new PostgresExecutionDAO(dataSource, objectMapper, indexDAO, maxPayloadChars);
    }

    @Bean
    @ConditionalOnMissingBean(MetadataDAO.class)
    public PostgresMetadataDAO postgresMetadataDAO(DataSource dataSource, ObjectMapper objectMapper) {
        return new PostgresMetadataDAO(dataSource, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean(IndexDAO.class)
    public PostgresIndexDAO postgresIndexDAO(
            DataSource dataSource,
            ObjectMapper objectMapper,
            ObjectProvider<SystemTaskRegistry> registryProvider) {
        return new PostgresIndexDAO(dataSource, objectMapper, registryProvider);
    }

    @Bean
    @ConditionalOnProperty(name = {"iflow.enabled", "iflow.scheduler.enabled"}, havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(WorkflowScheduleDAO.class)
    public PostgresWorkflowScheduleDAO postgresWorkflowScheduleDAO(DataSource dataSource, ObjectMapper objectMapper) {
        return new PostgresWorkflowScheduleDAO(dataSource, objectMapper);
    }
}
