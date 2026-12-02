# CloudTodo MCP 接入指南

CloudTodo 后端内置 [MCP](https://modelcontextprotocol.io/)（Model Context Protocol）服务端，AI Agent（Claude Code、Cline、Cherry Studio 等）可通过标准 MCP 客户端接入，**读取和创建任务、清单、分组，查看任务详情**。

- 协议版本：`2025-06-18`
- 传输：Streamable HTTP（单一端点，`POST` 收发 JSON-RPC 2.0，响应 `application/json`）
- 鉴权：API Key（推荐，Web 端侧边栏生成，长期有效）或登录 JWT（备选）
- 数据隔离：所有工具按当前登录用户隔离，与 REST API 一致

## 快速接入

### 1. 生成 API Key（推荐）

登录 Web 端 → 侧边栏底部「🔑 API Key 管理」→ 填写名称（如 Claude Code）→ 创建并立即复制。

- Key 以 `ctk_` 开头，**长期有效、仅限 MCP 端点**，可随时在管理弹窗中吊销（立即生效）
- 完整 Key 仅创建时展示一次，请立即保存；丢失只能吊销后重建

### 2. 配置 MCP 客户端

以 Claude Code 为例（其他客户端同理，关键是 HTTP 传输 + Authorization 头）：

```bash
claude mcp add --transport http cloudtodo http://localhost:8087/mcp \
  --header "Authorization: Bearer ctk_xxx"
```

Cherry Studio / Cline 等图形客户端：选择「Streamable HTTP」类型，地址填 `http://<服务器IP>:8087/mcp`，在 Headers 里加 `Authorization: Bearer ctk_xxx`（也支持 `X-Api-Key: ctk_xxx`）。

> 端口以服务端实际配置为准（仓库 `application.yml` 默认端口已调整为 12313，本文示例沿用部署环境惯用的 8087）。

### 备选：登录 JWT

不用 API Key 时，也可通过 REST 登录换取 JWT（默认 30 天有效，过期需重新登录并更新 header）：

```bash
curl -s http://localhost:8087/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"agent@example.com","password":"pass1234"}'
# 响应 {"token":"eyJ...","expiresAt":...,"user":{...}}，用法与 API Key 相同
```

### 3. 手工验证（curl 全流程）

```bash
TOKEN="<API Key 或 JWT>"
BASE="http://localhost:8087"

# 1) 握手（保存响应头里的 Mcp-Session-Id）
curl -si -X POST $BASE/mcp -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"curl","version":"1.0"}}}'

# 2) 初始化完成通知（返回 202，无响应体）
curl -s -o /dev/null -w '%{http_code}\n' -X POST $BASE/mcp \
  -H "Authorization: Bearer $TOKEN" -H "Mcp-Session-Id: $SESSION" \
  -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","method":"notifications/initialized"}'

# 3) 列出工具
curl -s -X POST $BASE/mcp -H "Authorization: Bearer $TOKEN" \
  -H "Mcp-Session-Id: $SESSION" -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":2,"method":"tools/list"}'

# 4) 创建清单 + 任务
curl -s -X POST $BASE/mcp -H "Authorization: Bearer $TOKEN" \
  -H "Mcp-Session-Id: $SESSION" -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"create_task","arguments":{"title":"买牛奶","dueDate":"2026-11-21","steps":[{"title":"保质期"}]}}}'

# 5) 查询/详情
curl -s -X POST $BASE/mcp -H "Authorization: Bearer $TOKEN" \
  -H "Mcp-Session-Id: $SESSION" -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"list_tasks","arguments":{"view":"all"}}}'
```

## 工具清单（7 个）

所有工具返回 JSON 文本（`content[0].text` 内为 JSON 字符串）。失败时返回 `isError:true` 与错误说明，不会断开会话。

### 读取类

| 工具 | 参数 | 说明 |
|---|---|---|
| `list_folders` | 无 | 我的分组（id、名称、排序权重） |
| `list_lists` | 无 | 我的清单（id、名称、folderId、颜色、图标） |
| `list_tasks` | `listId?`、`view?`、`from?`、`to?`、`q?`、`sort?` | 任务列表。`view`：`myday`/`important`/`planned`/`all`/`completed`/`trash`/`calendar`（需 `from`+`to`，YYYY-MM-DD 闭区间，含已完成）；`sort`：`smart`(默认)/`due`/`importance`/`alpha`/`created`/`manual` |
| `get_task` | `id`（必填） | 任务详情：标题、备注、截止/任务时间/提醒、重要、我的一天、完成状态、重复规则、步骤、附件数 |

### 创建类

| 工具 | 参数 | 说明 |
|---|---|---|
| `create_folder` | `name`（必填，≤128）、`sortOrder?` | 创建分组，返回新分组（`id` 可用于 `create_list`） |
| `create_list` | `name`（必填，≤128）、`folderId?`、`color?`、`icon?` | 创建清单，返回新清单（`id` 可用于 `create_task`） |
| `create_task` | `title`（必填，≤512）、`listId?`、`notes?`、`dueDate?`、`dueTime?`、`dueEndTime?`、`reminderAt?`、`important?`、`myDayDate?`、`repeatType?`、`repeatInterval?`、`sortOrder?`、`steps?` | 创建任务，返回任务全字段 |

日期格式：`dueDate`/`myDayDate` 为 `YYYY-MM-DD`，`dueTime`/`dueEndTime` 为 `HH:mm`（结束需晚于开始；`dueTime` 空 = 全天任务），`reminderAt` 为 `YYYY-MM-DDTHH:mm`。`repeatType` 取 `NONE`/`DAILY`/`WEEKLY`/`MONTHLY`/`YEARLY`，`repeatInterval` 为间隔（默认 1）。`steps` 为 `[{"title": "...", "completed": false}]` 数组，**全量替换语义**（与 Web 端一致）。

任务字段与 REST API 完全一致，详见 [API.md](API.md)。

## 协议行为

| 场景 | 行为 |
|---|---|
| 握手 | `initialize` 返回 `Mcp-Session-Id` 响应头，后续请求必须携带；会话 24 小时有效，绑定发起用户（他人 token 复用会话返回 404） |
| 通知 | `notifications/*` 返回 `202 Accepted`，无响应体 |
| `ping` | 返回空 result |
| 协议版本头 | 后续请求若带 `MCP-Protocol-Version` 且非 `2025-06-18`，返回 400 |
| 结束会话 | `DELETE /mcp`（带 session 头），幂等 |
| SSE 流 | 不提供，`GET /mcp` 返回 405 |
| 错误码 | JSON-RPC：`-32700` 解析失败、`-32600` 非法请求、`-32601` 方法不存在、`-32602` 参数/工具不存在、`-32603` 内部错误 |
| 未登录 | 无 `Authorization` 头返回 401（与 REST API 相同的报文格式） |

## 当前限制（v1）

- 仅读取 + 创建；`update_task`/`complete_task`/`delete_task` 等写操作尚未开放（服务端能力已具备，后续版本按同一模式追加）。
- 不含附件上传/下载工具（附件仍走 REST 接口）。
- 不含 OAuth：凭据支持 API Key（推荐，无过期）或登录 JWT（30 天过期后需重新登录更新 header）。
- 会话仅存内存，服务重启后客户端需重新 `initialize`（MCP 客户端会自动处理）。

## 安全说明

- `/mcp/**` 与 REST API 走同一套 Spring Security 过滤链，未携带有效凭据的请求在到达 MCP 逻辑前即被拒绝（401）。
- 凭据两种：API Key（`ctk_` 前缀，**仅限 `/mcp/**`**，用于 REST 接口返回 403）与登录 JWT（全部接口可用）。API Key 服务端只存 SHA-256 哈希，明文仅创建时返回一次，吊销立即生效；生成/管理接口见 [API.md](API.md) 的 `/api/keys` 一节。
- 会话绑定 userId：即使 session id 泄露，其他用户的凭据也无法使用（返回 404）。
- 所有工具经 Service 层的 `CurrentUserService` 取当前用户，Agent 只能看到/操作自己的数据。
