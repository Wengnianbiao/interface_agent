# iFlow

**AI 驱动的零边际成本集成中间件** —— 一个基于 Spring Boot 的可插拔工作流引擎，支持可视化配置，让接口集成像搭积木一样简单。

## ✨ 核心价值

- 🤖 **AI 协作配置**：通过 AI Agent 自动理解接口文档，生成工作流配置
- 🔌 **可插拔设计**：作为 Spring Boot Starter 集成，提供本地 demo 用于调试和演示
- 🎨 **可视化编排**：无需编码，通过配置页面即可完成接口集成
- 🔄 **多协议支持**：HTTP、数据库、WebService 等多种调用方式
- 🧪 **Mock 仿真**：内置 Mock 功能，支持接口测试与联调

## 📦 模块结构

```
iflow/
├── iflow-common              # 基础设施层（通用工具类、枚举、异常定义）
├── iflow-repository          # 数据访问层（厂商 DAO、领域模型）
├── iflow-core                # 工作流核心（执行器、Decider、系统任务抽象）
├── iflow-scheduler           # 工作流定时计划和触发
├── iflow-gateway              # 入站网关（Open API / Jarvis / HL7 协议暴露与路由）
├── iflow-console             # 控制台服务层（后台管理接口）
├── iflow-ai                  # AI智能代理层（MCP接口、AI配置专家）
├── iflow-spring-boot-starter # Spring Boot Starter（自动配置、属性绑定）
└── iflow-demo                # 本地调试与演示应用（通过 -Pdemo 按需构建）
```

## 🚀 快速开始

### 环境要求

- JDK 21（编译与运行）；SPI 在线扩展依赖 JDK 编译器，运行时也应使用完整 JDK。
- 作为 Starter 集成时，宿主应用同样需要使用 Java 21 或更高版本。
- Docker 默认使用 `eclipse-temurin:21-jdk-jammy`，自定义 `BASE_IMAGE` 时也需提供 JDK 21 或更高版本。

### 默认项目构建

```bash
# 构建正式模块，不包含 demo
mvn clean package -Dmaven.test.skip=true
```

`iflow-demo` 的源码、配置和 POM 正常纳入 Git 管理，通过 Maven `demo` profile 按需加入构建，demo 制品不发布到 Maven 仓库。

### 方式一：本地 demo 调试

```bash
# 编译打包 demo 及其依赖模块
mvn -Pdemo -pl iflow-demo -am clean package -Dmaven.test.skip=true

# 初始化 MySQL 数据库
mysql -u root -p < docs/init_mysql/01_create_database.sql
mysql -u root -p iflow < docs/init_mysql/02_schema.sql

# 运行 demo（默认使用 Spring local profile）
java -jar iflow-demo/target/iflow.jar

# 访问配置页面
http://localhost:8099
```

在 IDEA 的 Maven 面板启用 `demo` profile 并重新加载项目后，即可运行或调试 `com.helianhealth.iflow.persistence.IflowApplication`。Maven `demo` profile 只控制模块是否加入构建，与 Spring 运行环境 profile 独立。

### 方式二：作为 Starter 集成

**1. 添加依赖**

```xml
<dependency>
    <groupId>com.helianhealth</groupId>
    <artifactId>iflow-spring-boot-starter</artifactId>
    <version>2.0.0</version>
</dependency>
```

**2. 配置数据源**

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/iflow
    username: ${IFLOW_DB_USERNAME}
    password: ${IFLOW_DB_PASSWORD}

iflow:
  repository:
    type: mysql
  queue:
    type: memory
  scheduler:
    enabled: true
```

**3. 启动应用**

在目标数据库或 schema 中执行对应的建表脚本，配置 `spring.datasource.url`、`spring.datasource.driver-class-name` 和 `iflow.repository.type`，再启动宿主应用。

| 仓储数据库 | `iflow.repository.type` | JDBC 驱动类 | 建表脚本 |
|---|---|---|---|
| MySQL | `mysql` | `com.mysql.cj.jdbc.Driver` | [MySQL](docs/init_mysql/02_schema.sql) |
| PostgreSQL | `postgres` 或 `postgresql` | `org.postgresql.Driver` | [PostgreSQL](docs/init_postgres/02_schema.sql) |
| SQL Server 2016+（数据库兼容级别 130+） | `sqlserver` | `com.microsoft.sqlserver.jdbc.SQLServerDriver` | [SQL Server](docs/init_sqlserver/02_schema.sql) |
| Oracle 19c+ | `oracle` | `oracle.jdbc.OracleDriver` | [Oracle，使用 SQL*Plus 或 SQLcl 执行](docs/init_oracle/02_schema.sql) |
| openGauss 6.0+（PG 兼容模式） | `opengauss` | `org.opengauss.Driver` | [openGauss，使用 gsql 执行](docs/init_opengauss/02_schema.sql) |
| KingbaseES（PG 兼容模式） | `kingbase` | `com.kingbase8.Driver` | [共用建表脚本](docs/init_postgres/02_schema.sql) |

Starter 自动装配引擎、五类系统任务、入站网关、控制台、定时调度和 MCP。宿主可单独提供 `IndexDAO`、`ExecutionDAO`、`MetadataDAO` 或 `WorkflowScheduleDAO` Bean。控制台页面使用宿主应用的地址和 context path。

内置仓储使用 `iflow.repository.execution-payload-max-chars` 控制执行数据的落库截断上限，默认 `2000000`，最小为 `2`。工作流和任务的输入、输出各自按序列化后的完整 JSON 字符数计量。包含 Base64 的报文可按整份输入或输出的长度调高上限，例如在应用的 `application.yml` 中配置：

```yaml
iflow:
  repository:
    execution-payload-max-chars: 3000000
```

应用重启后，配置作用于后续写入。已截断的数据需要用原始报文重新执行才能完整写入。

可在已建表的独立测试库运行 `RepositoryContractTest`，验证实际驱动下的索引、版本和定时计划行为。设置 `IFLOW_TEST_REPOSITORY_TYPE`、`IFLOW_TEST_JDBC_URL`、`IFLOW_TEST_JDBC_USER` 和 `IFLOW_TEST_JDBC_PASSWORD` 后执行：

```bash
mvn -pl iflow-repository -am -Dtest=RepositoryContractTest -Dsurefire.failIfNoSpecifiedTests=false test
```

默认构建和 Starter 依赖均不包含 demo。

### Docker 演示

安装 Node.js 22 LTS、pnpm 和 Docker 后，执行以下命令构建 demo 镜像和导出包：

```bash
./docker/build-image.sh
```

脚本先运行前端全量测试并构建前端，再启用 Maven `demo` profile 执行后端测试和打包。测试失败时，脚本会在构建镜像前退出。

## 🏗️ 架构设计

### 模块依赖关系

```
iflow-common (基础层)
    ↑
    ├── iflow-repository
    ├── iflow-core
    ├── iflow-scheduler
    ├── iflow-gateway
    ├── iflow-console
    ├── iflow-ai
    └── iflow-spring-boot-starter
```

`iflow-demo` 按需装配运行所需模块，作为本地调试与演示入口，不属于默认构建模块。

### 核心特性

- **模块化分层架构**：基础层（common）→ 数据层（repository）→ 核心层（core）→ 服务层（scheduler、gateway、console、ai）→ 自动配置（starter）
- **SPI 扩展**支持动态注册，可调用 HTTP、WebService、JDBC 等协议客户端。
- **JDBC 任务**默认携带 MySQL、PostgreSQL、SQL Server、Oracle、openGauss、Kingbase 驱动，编辑器按厂商切换连接 URL 模板。
- **配置化驱动**：工作流配置存储在数据库，支持动态修改无需重启，参数映射支持 SpEL 表达式
- **AI智能协作**：内置MCP接口，支持AI Agent自动理解接口文档并生成配置
- **可视化管理**：提供 React 前端控制台，支持工作流可视化编排和参数配置
- **内存异步队列**在当前进程内调度异步任务。进程重启时清理未结束的执行实例。

## 🤖 AI 协作配置

本项目支持通过 AI Agent 自动生成接口配置，采用**文档驱动 + 配置化**的设计理念：

```
┌─────────────────────────┐
│  接口文档               │
│  (API Specification)   │
└───────────┬─────────────┘
            ↓
┌─────────────────────────┐
│  AI Agent              │
│  理解文档 → 生成配置    │
└───────────┬─────────────┘
            ↓
┌─────────────────────────┐
│  iFlow       │
│  工作流 + 节点 + 映射   │
└─────────────────────────┘
```

### 核心优势

- **文档驱动**：将接口配置规则显式化，AI 可直接理解和执行
- **零编码集成**：通过配置即可完成接口对接，无需编写代码
- **工具无关**：支持任何 Coding Agent（Qoder、Cursor、Claude 等）

### AI 对接方式

iFlow 提供 [MCP 2026-07-28 Streamable HTTP](https://modelcontextprotocol.io/specification/2026-07-28/basic/transports/streamable-http) 端点。支持该版本的客户端可以直接向 `POST /mcp` 发送 `server/discover` 获取服务信息，或发送 `tools/list` 读取工具清单。每个 JSON-RPC 2.0 请求独立携带协议版本和客户端能力。当前内置工具清单为空。

可用以下请求验证接入（按部署调整地址）：

```bash
curl 'http://127.0.0.1:8099/mcp' \
  -H 'Content-Type: application/json' \
  -H 'Accept: application/json, text/event-stream' \
  -H 'MCP-Protocol-Version: 2026-07-28' \
  -H 'Mcp-Method: tools/list' \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list","params":{"_meta":{"io.modelcontextprotocol/protocolVersion":"2026-07-28","io.modelcontextprotocol/clientCapabilities":{}}}}'
```

Starter 在 Servlet 宿主中默认启用端点。`iflow.mcp.enabled=false` 可关闭 MCP，`iflow.mcp.base-path` 可修改路径。浏览器发送 `Origin` 时，服务端按 `iflow.mcp.allowed-origins` 精确校验来源。调用具名工具时，`Mcp-Name` 请求头须与请求体的 `params.name` 一致。

---

## 📄 许可证

Copyright © 2025
