package com.helianhealth.iflow.ai.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.helianhealth.iflow.ai.mcp.dispatcher.McpToolDispatcher;
import com.helianhealth.iflow.ai.mcp.jsonrpc.JsonRpcError;
import com.helianhealth.iflow.ai.mcp.jsonrpc.JsonRpcResponse;
import com.helianhealth.iflow.common.exception.WorkFlowException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class McpRequestProcessor {

    static final String PROTOCOL_VERSION = "2026-07-28";

    private final ObjectMapper objectMapper;
    private final McpToolRegistry toolRegistry;
    private final McpServerProperties properties;

    public McpRequestProcessor(ObjectMapper objectMapper, McpToolRegistry toolRegistry, McpServerProperties properties) {
        this.objectMapper = objectMapper;
        this.toolRegistry = toolRegistry;
        this.properties = properties;
    }

    public JsonRpcResponse process(JsonNode id, String method, JsonNode params) {
        ObjectNode result = objectMapper.createObjectNode();
        result.put("resultType", "complete");
        result.putObject("_meta").putObject("io.modelcontextprotocol/serverInfo")
                .put("name", properties.getServerName()).put("version", properties.getServerVersion());

        switch (method) {
            case "server/discover" -> {
                result.putArray("supportedVersions").add(PROTOCOL_VERSION);
                result.putObject("capabilities").putObject("tools");
                if (properties.getInstructions() != null && !properties.getInstructions().isBlank()) {
                    result.put("instructions", properties.getInstructions());
                }
            }
            case "tools/list" -> {
                if (params.has("cursor")) {
                    return JsonRpcResponse.failure(id, JsonRpcError.of(JsonRpcError.INVALID_PARAMS, "Invalid tools cursor"));
                }
                result.set("tools", objectMapper.valueToTree(toolRegistry.listTools()));
            }
            case "tools/call" -> {
                String name = params.path("name").textValue();
                JsonNode arguments = params.get("arguments");
                if (name == null || name.isBlank() || (arguments != null && !arguments.isObject())) {
                    return JsonRpcResponse.failure(id, JsonRpcError.of(JsonRpcError.INVALID_PARAMS, "Invalid tool parameters"));
                }
                McpToolDispatcher dispatcher = toolRegistry.findDispatcher(name);
                if (dispatcher == null) {
                    return JsonRpcResponse.failure(id, JsonRpcError.of(JsonRpcError.INVALID_PARAMS, "Unknown tool: " + name));
                }
                try {
                    JsonNode output = objectMapper.valueToTree(dispatcher.call(
                            arguments == null ? objectMapper.createObjectNode() : arguments));
                    result.putArray("content").addObject().put("type", "text").put("text", output.toString());
                    result.set("structuredContent", output);
                } catch (IllegalArgumentException | WorkFlowException e) {
                    String message = e instanceof WorkFlowException workflowError ? workflowError.getErrorMessage() : e.getMessage();
                    result.put("isError", true);
                    result.putArray("content").addObject().put("type", "text")
                            .put("text", message == null ? "Tool execution failed" : message);
                } catch (RuntimeException e) {
                    log.error("Error calling MCP tool {}", name, e);
                    return JsonRpcResponse.failure(id, JsonRpcError.of(JsonRpcError.INTERNAL_ERROR, "Internal tool error"));
                }
                return JsonRpcResponse.success(id, result);
            }
            default -> {
                return JsonRpcResponse.failure(id, JsonRpcError.of(JsonRpcError.METHOD_NOT_FOUND, "Unknown method: " + method));
            }
        }
        result.put("ttlMs", 0);
        result.put("cacheScope", "private");
        return JsonRpcResponse.success(id, result);
    }
}
