package com.helianhealth.iflow.gateway.rest;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.helianhealth.iflow.common.domain.run.StartWorkflowRequest;
import com.helianhealth.iflow.common.exception.WorkFlowConfigException;
import com.helianhealth.iflow.common.exception.WorkFlowErrorCode;
import com.helianhealth.iflow.common.exception.WorkFlowException;
import com.helianhealth.iflow.common.utils.XmlMapParser;
import com.helianhealth.iflow.core.model.WorkflowModel;
import com.helianhealth.iflow.core.service.WorkflowExecutionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
@Slf4j
public class OpenApiServiceImpl implements OpenApiService {

    private static final String RESPONSE_KEY = "response";
    private static final JsonFactory JSON_FACTORY = new JsonFactory();

    private final WorkflowExecutionService workflowExecutionService;
    private final ObjectWriter jsonWriter;

    public OpenApiServiceImpl(WorkflowExecutionService workflowExecutionService, ObjectMapper objectMapper) {
        this.workflowExecutionService = workflowExecutionService;
        this.jsonWriter = objectMapper.copy()
                .setSerializationInclusion(JsonInclude.Include.ALWAYS)
                .writer().without(SerializationFeature.INDENT_OUTPUT);
    }

    @Override
    public ResponseEntity<String> invoke(OpenApiRequest request) {
        String workflowRoute = normalizeWorkflowRoute(request.path());
        try {
            WorkflowModel executed =
                    workflowExecutionService.startWorkflowSync(
                            StartWorkflowRequest.builder()
                                    .route(workflowRoute)
                                    .input(request.toWorkflowInput())
                                    .build());
            return toOpenApiResponse(executed);
        } catch (WorkFlowConfigException e) {
            if (e.getErrorCode() == WorkFlowErrorCode.WORKFLOW_NOT_FOUND.getCode()) {
                log.error("open api接口未匹配工作流, route={}", workflowRoute);
                return buildErrorResponse(
                        WorkFlowErrorCode.METHOD_NOT_SUPPORT.getCode(), "route=" + workflowRoute);
            }
            log.error("open api调度异常, route={}: {}", workflowRoute, e.getMessage(), e);
            return buildErrorResponse(e.getErrorCode(), e.getErrorMessage());
        } catch (WorkFlowException e) {
            log.error("open api调度异常, route={}: {}", workflowRoute, e.getMessage(), e);
            return buildErrorResponse(e.getErrorCode(), e.getErrorMessage());
        } catch (Exception e) {
            log.error("open api调度未知异常, route={}", workflowRoute, e);
            return buildErrorResponse(WorkFlowErrorCode.INTERNAL_ERROR.getCode(), extractRootCauseMessage(e));
        }
    }

    /**
     * Open API 用请求路径作为工作流 route；去掉前导 {@code /}。
     */
    static String normalizeWorkflowRoute(String routeKey) {
        if (!StringUtils.hasText(routeKey)) {
            return routeKey;
        }
        String route = routeKey.trim();
        while (route.startsWith("/")) {
            route = route.substring(1);
        }
        return route;
    }

    private ResponseEntity<String> toOpenApiResponse(WorkflowModel workflow) {
        if (!workflow.getStatus().isSuccessful()) {
            return buildErrorResponse(
                    WorkFlowErrorCode.INTERNAL_ERROR.getCode(),
                    resolveFailureMessage(workflow));
        }
        Object output = workflow.getOutput();
        if (output instanceof Map<?, ?> map && map.get(RESPONSE_KEY) != null) {
            output = String.valueOf(map.get(RESPONSE_KEY));
        }
        if (output instanceof String text) {
            return ResponseEntity.ok().contentType(detectContentType(text)).body(text);
        }
        return jsonResponse(output);
    }

    private static MediaType detectContentType(String text) {
        // 字符串解析器将 BOM 视为正文字符，只在 XML 格式检测时跳过它。
        String xml = text.startsWith("\uFEFF") ? text.substring(1) : text;
        if (xml.stripLeading().startsWith("<")) {
            try {
                XmlMapParser.parse(xml);
                return XML_RESPONSE_TYPE;
            } catch (IllegalArgumentException e) {
                return TEXT_RESPONSE_TYPE;
            }
        }
        try (JsonParser parser = JSON_FACTORY.createParser(text)) {
            if (parser.nextToken() != null) {
                parser.skipChildren();
                if (parser.nextToken() == null) {
                    return MediaType.APPLICATION_JSON;
                }
            }
        } catch (IOException e) {
            return TEXT_RESPONSE_TYPE;
        }
        return TEXT_RESPONSE_TYPE;
    }

    private String resolveFailureMessage(WorkflowModel workflow) {
        if (StringUtils.hasText(workflow.getReasonForInCompletion())) {
            return workflow.getReasonForInCompletion();
        }
        return workflow.getStatus().name();
    }

    private ResponseEntity<String> buildErrorResponse(int code, String message) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", code);
        if (message != null) {
            error.put("message", message);
        }
        return jsonResponse(error);
    }

    private ResponseEntity<String> jsonResponse(Object value) {
        try {
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(jsonWriter.writeValueAsString(value));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("JSON序列化失败: " + e.getMessage(), e);
        }
    }

    private String extractRootCauseMessage(Throwable e) {
        Throwable current = e;
        while (current != null) {
            if (current.getMessage() != null && !current.getMessage().isEmpty()) {
                return current.getMessage();
            }
            current = current.getCause();
        }
        return e.getClass().getName();
    }
}
