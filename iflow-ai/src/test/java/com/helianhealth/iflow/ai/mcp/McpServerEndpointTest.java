package com.helianhealth.iflow.ai.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = McpServerEndpointTest.TestApp.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"server.address=127.0.0.1", "iflow.mcp.allowed-origins[0]=https://console.example"})
class McpServerEndpointTest {
    private static final String VERSION = "2026-07-28";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(McpServerConfiguration.class)
    static class TestApp {
    }

    @Test
    void listsToolsWithoutDiscoveryOrSession() throws Exception {
        HttpResponse<String> response = post("tools/list", message("tools/list"));
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("MCP-Session-Id").isEmpty());
        JsonNode rpc = JSON.readTree(response.body());
        assertEquals(7, rpc.path("id").intValue());
        JsonNode result = rpc.required("result");
        assertEquals("complete", result.required("resultType").textValue());
        assertEquals(JSON.createArrayNode(), result.required("tools"));
        assertEquals("private", result.required("cacheScope").textValue());
        assertEquals(0, result.required("ttlMs").intValue());
    }

    @Test
    void discoversOneVersionAndTheToolCapability() throws Exception {
        HttpResponse<String> response = post("server/discover", message("server/discover"), "Origin", "https://console.example");
        assertEquals(200, response.statusCode());
        JsonNode result = JSON.readTree(response.body()).required("result");
        assertEquals(JSON.createArrayNode().add(VERSION), result.required("supportedVersions"));
        assertTrue(result.at("/capabilities/tools").isObject());
        assertEquals("iflow", result.path("_meta").path("io.modelcontextprotocol/serverInfo").path("name").textValue());
    }

    @Test
    void reportsOnlySupportedVersion() throws Exception {
        ObjectNode body = message("tools/list");
        ((ObjectNode) body.at("/params/_meta")).put("io.modelcontextprotocol/protocolVersion", "2025-11-25");
        HttpResponse<String> response = send(request().header("MCP-Protocol-Version", "2025-11-25")
                .header("Mcp-Method", "tools/list").POST(HttpRequest.BodyPublishers.ofString(body.toString())));
        assertError(response, 400, -32022);
        assertEquals(JSON.createArrayNode().add(VERSION), JSON.readTree(response.body()).at("/error/data/supported"));
    }

    @Test
    void requiresMatchingHeadersAndClientCapabilities() throws Exception {
        assertError(post("tools/call", message("tools/list")), 400, -32020);
        ObjectNode call = message("tools/call");
        ((ObjectNode) call.get("params")).put("name", "agent_health");
        assertError(post("tools/call", call), 400, -32020);
        assertError(post("tools/call", call, "Mcp-Name", "other"), 400, -32020);
        assertError(post("tools/call", call, "Mcp-Name", "agent_health"), 200, -32602);
        ((ObjectNode) call.at("/params/_meta")).remove("io.modelcontextprotocol/clientCapabilities");
        assertError(post("tools/call", call, "Mcp-Name", "agent_health"), 400, -32602);
    }

    @ParameterizedTest
    @ValueSource(strings = {"initialize", "ping", "notifications/initialized", "unsupported"})
    void rejectsUnknownMethods(String method) throws Exception {
        assertError(post(method, message(method)), 404, -32601);
    }

    @Test
    void rejectsOldHandshakeMalformedRequestsAndOtherOrigins() throws Exception {
        assertError(send(request().POST(HttpRequest.BodyPublishers.ofString(
                "{\"id\":1,\"jsonrpc\":\"2.0\",\"method\":\"initialize\"}"))), 400, -32020);
        assertError(send(request().POST(HttpRequest.BodyPublishers.ofString("{"))), 400, -32700);
        assertError(send(request().POST(HttpRequest.BodyPublishers.ofString("[]"))), 400, -32600);
        assertEquals(403, post("tools/list", message("tools/list"), "Origin", "https://untrusted.example").statusCode());
        assertEquals(405, send(request().GET()).statusCode());
        assertEquals(405, send(request().DELETE()).statusCode());
    }

    private ObjectNode message(String method) {
        ObjectNode body = JSON.createObjectNode().put("jsonrpc", "2.0").put("id", 7).put("method", method);
        body.putObject("params").putObject("_meta").put("io.modelcontextprotocol/protocolVersion", VERSION)
                .putObject("io.modelcontextprotocol/clientCapabilities");
        return body;
    }

    private HttpResponse<String> post(String method, ObjectNode body, String... headers) throws Exception {
        HttpRequest.Builder builder = request().header("Mcp-Method", method).header("MCP-Protocol-Version", VERSION);
        if (headers.length > 0) {
            builder.headers(headers);
        }
        return send(builder.POST(HttpRequest.BodyPublishers.ofString(body.toString())));
    }

    private HttpRequest.Builder request() {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/mcp")).timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json").header("Accept", "application/json, text/event-stream");
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void assertError(HttpResponse<String> response, int status, int code) throws Exception {
        assertEquals(status, response.statusCode(), response.body());
        assertEquals(code, JSON.readTree(response.body()).at("/error/code").intValue(), response.body());
    }
}
