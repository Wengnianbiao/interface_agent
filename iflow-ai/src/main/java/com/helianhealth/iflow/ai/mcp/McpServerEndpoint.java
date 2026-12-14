package com.helianhealth.iflow.ai.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.helianhealth.iflow.ai.mcp.jsonrpc.JsonRpcError;
import com.helianhealth.iflow.ai.mcp.jsonrpc.JsonRpcResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("${iflow.mcp.base-path:/mcp}")
@ConditionalOnProperty(prefix = "iflow.mcp", name = "enabled", havingValue = "true", matchIfMissing = true)
public class McpServerEndpoint {

    private static final String VERSION_HEADER = "MCP-Protocol-Version";
    private static final String METHOD_HEADER = "Mcp-Method";
    private static final String NAME_HEADER = "Mcp-Name";

    private final McpServerProperties properties;
    private final McpRequestProcessor processor;

    public McpServerEndpoint(McpServerProperties properties, McpRequestProcessor processor) {
        this.properties = properties;
        this.processor = processor;
    }

    @ModelAttribute
    public void validateOrigin(@RequestHeader HttpHeaders headers) {
        List<String> origins = headers.get(HttpHeaders.ORIGIN);
        if (origins != null && (origins.size() != 1 || !properties.getAllowedOrigins().contains(origins.getFirst()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid MCP Origin");
        }
    }

    @PostMapping
    public ResponseEntity<JsonRpcResponse> handlePost(@RequestHeader HttpHeaders headers,
                                                       @RequestBody(required = false) JsonNode body) {
        if (body == null || !body.isObject() || !"2.0".equals(body.path("jsonrpc").textValue())
                || !body.path("method").isTextual() || body.get("method").textValue().isBlank()
                || body.has("result") || body.has("error")) {
            return badRequest(null, JsonRpcError.INVALID_REQUEST, "Invalid JSON-RPC request");
        }
        JsonNode id = body.path("id");
        if (!id.isTextual() && !id.isIntegralNumber()) {
            return badRequest(null, JsonRpcError.INVALID_REQUEST, "Expected a request with a string or integer id");
        }
        String method = body.get("method").textValue();
        JsonNode params = body.path("params");
        JsonNode meta = params.path("_meta");
        if (!headers.containsKey(VERSION_HEADER) || !List.of(method).equals(headers.get(METHOD_HEADER))) {
            return badRequest(id, JsonRpcError.HEADER_MISMATCH, "Missing or mismatched MCP protocol or method header");
        }
        String version = meta.path("io.modelcontextprotocol/protocolVersion").textValue();
        if (version == null || !meta.path("io.modelcontextprotocol/clientCapabilities").isObject()) {
            return badRequest(id, JsonRpcError.INVALID_PARAMS, "Expected protocolVersion and clientCapabilities in params._meta");
        }
        if (!List.of(version).equals(headers.get(VERSION_HEADER)) || !nameMatches(headers, method, params)) {
            return badRequest(id, JsonRpcError.HEADER_MISMATCH, "MCP headers do not match the request");
        }
        if (!McpRequestProcessor.PROTOCOL_VERSION.equals(version)) {
            return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body(JsonRpcResponse.failure(id,
                    JsonRpcError.of(JsonRpcError.UNSUPPORTED_VERSION, "Unsupported protocol version",
                            Map.of("supported", List.of(McpRequestProcessor.PROTOCOL_VERSION), "requested", version))));
        }
        JsonRpcResponse response = processor.process(id, method, params);
        HttpStatus status = HttpStatus.OK;
        if (response.getError() != null && response.getError().getCode() == JsonRpcError.METHOD_NOT_FOUND) {
            status = HttpStatus.NOT_FOUND;
        }
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(response);
    }

    private boolean nameMatches(HttpHeaders headers, String method, JsonNode params) {
        String field = switch (method) {
            case "tools/call", "prompts/get" -> "name";
            case "resources/read" -> "uri";
            default -> null;
        };
        List<String> values = headers.get(NAME_HEADER);
        if (field == null) {
            return values == null;
        }
        String expected = params.path(field).textValue();
        if (values == null || values.size() != 1 || expected == null) {
            return false;
        }
        String value = values.getFirst();
        if (value.startsWith("=?base64?") && value.endsWith("?=")) {
            try {
                return value.length() >= 11 && Arrays.equals(expected.getBytes(StandardCharsets.UTF_8),
                        Base64.getDecoder().decode(value.substring(9, value.length() - 2)));
            } catch (IllegalArgumentException e) {
                return false;
            }
        }
        return value.equals(expected);
    }

    private ResponseEntity<JsonRpcResponse> badRequest(JsonNode id, int code, String message) {
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
                .body(JsonRpcResponse.failure(id, JsonRpcError.of(code, message)));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<JsonRpcResponse> malformedJson() {
        return badRequest(null, JsonRpcError.PARSE_ERROR, "Invalid JSON");
    }

    // 显式占用 MCP 路径，避免其他 HTTP 方法落入工作流的通配路由。
    @RequestMapping
    public ResponseEntity<Void> methodNotAllowed() {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).allow(HttpMethod.POST).build();
    }
}
