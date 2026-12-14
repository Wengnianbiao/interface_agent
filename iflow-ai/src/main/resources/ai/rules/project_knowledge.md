# iFlow MCP

`iflow-ai` 提供 MCP `2026-07-28` 无状态 Streamable HTTP 端点。客户端直接发送带版本元数据的 JSON-RPC 请求。

| 组件 | 职责 |
|------|------|
| `McpServerEndpoint` | 校验 HTTP 来源、请求头及 JSON-RPC 请求，返回 HTTP 响应 |
| `McpRequestProcessor` | 处理 `server/discover`、`tools/list`、`tools/call` |
| `McpToolRegistry` | 将工具清单中的名称与 Spring 容器里的 `McpToolDispatcher` 配对 |

默认清单 `classpath:mcp/tool-schemas.json` 为空。新增业务工具时，在清单中声明工具及参数 schema，并注册同名的 `McpToolDispatcher` Bean。工作流工具调用 Core 服务，例如按 `route` 和 `version` 调用 `MetadataService` 查询定义。Core 服务使用 DAO 接口，`iflow-repository` 提供持久化实现。
