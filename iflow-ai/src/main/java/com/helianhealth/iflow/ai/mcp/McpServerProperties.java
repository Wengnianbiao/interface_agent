package com.helianhealth.iflow.ai.mcp;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/** Streamable HTTP 端点、服务标识及工具清单配置。 */
@ConfigurationProperties(prefix = "iflow.mcp")
public class McpServerProperties {

    private boolean enabled = true;
    private String basePath = "/mcp";
    private String serverName = "iflow";
    private String serverVersion = "1.0.0";
    private List<String> allowedOrigins = List.of();
    private String instructions;
    private String schemaLocation = "classpath:mcp/tool-schemas.json";

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getBasePath() {
        return basePath;
    }

    public void setBasePath(String basePath) {
        this.basePath = basePath;
    }

    public String getServerName() {
        return serverName;
    }

    public void setServerName(String serverName) {
        this.serverName = serverName;
    }

    public String getServerVersion() {
        return serverVersion;
    }

    public void setServerVersion(String serverVersion) {
        this.serverVersion = serverVersion;
    }

    public List<String> getAllowedOrigins() {
        return allowedOrigins;
    }

    public void setAllowedOrigins(List<String> allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    public String getInstructions() {
        return instructions;
    }

    public void setInstructions(String instructions) {
        this.instructions = instructions;
    }

    public String getSchemaLocation() {
        return schemaLocation;
    }

    public void setSchemaLocation(String schemaLocation) {
        this.schemaLocation = schemaLocation;
    }
}
