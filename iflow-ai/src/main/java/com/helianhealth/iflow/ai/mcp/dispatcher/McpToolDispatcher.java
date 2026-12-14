package com.helianhealth.iflow.ai.mcp.dispatcher;

import com.fasterxml.jackson.databind.JsonNode;

/** MCP 工具适配器。工作流工具通过 Core 服务读取或操作工作流。 */
public interface McpToolDispatcher {

    String toolName();

    Object call(JsonNode arguments);
}
