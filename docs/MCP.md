# CloudTodo MCP 接入指南

CloudTodo 后端内置 [MCP](https://modelcontextprotocol.io/)（Model Context Protocol）服务端，AI Agent（Claude Code、Cline、Cherry Studio 等）可通过标准 MCP 客户端接入，**读取和创建任务、清单、分组，查看任务详情**。

- 协议版本：`2025-06-18`
- 传输：Streamable HTTP（单一端点，`POST` 收发 JSON-RPC 2.0，响应 `application/json`）
- 鉴权：复用现有 JWT（与 Web 端登录 token 完全相同）
- 数据隔离：所有工具按当前登录用户隔离，与 REST API 一致

## 快速接入

### 1. 拿 token

通过 REST 接口注册/登录获取 JWT（默认 30 天有效）：

```bash
curl -s http://localhost:8087/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"agent@example.com","password":"pass1234","displayName":"Agent"}'
# 响应 {"token":"eyJ...","expiresAt":...,"user":{...}}
```

### 2. 配置 MCP 客户端

以 Claude Code 为例（其他客户端同理，关键是 HTTP 传输 + Authorization 头）：

```bash
claude mcp add --transport http cloudtodo http://localhost:8087/mcp \
  --header "Authorization: Bearer <上一步的 token>"
```

Cherry Studio / Cline 等图形客户端：选择「Streamable HTTP」类型，地址填 `http://<服务器IP>:8087/mcp`，在 Headers 里加 `Authorization: Bearer <token>`。

> 端口以服务端实际配置为准（默认 `application.yml` 中为 8087，部分环境为 8080）。

### 3. 手工验证（curl 全流程）

```bash
TOKEN="<token>"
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
| `list_tasks` | `listId?`、`view?`、`q?`、`sort?` | 任务列表。`view`：`myday`/`important`/`planned`/`all`/`completed`/`trash`；`sort`：`smart`(默认)/`due`/`importance`/`alpha`/`created`/`manual` |
| `get_task` | `id`（必填） | 任务详情：标题、备注、截止/提醒、重要、我的一天、完成状态、重复规则、步骤、附件数 |

### 创建类

| 工具 | 参数 | 说明 |
|---|---|---|
| `create_folder` | `name`（必填，≤128）、`sortOrder?` | 创建分组，返回新分组（`id` 可用于 `create_list`） |
| `create_list` | `name`（必填，≤128）、`folderId?`、`color?`、`icon?` | 创建清单，返回新清单（`id` 可用于 `create_task`） |
| `create_task` | `title`（必填，≤512）、`listId?`、`notes?`、`dueDate?`、`reminderAt?`、`important?`、`myDayDate?`、`repeatType?`、`repeatInterval?`、`sortOrder?`、`steps?` | 创建任务，返回任务全字段 |

日期格式：`dueDate`/`myDayDate` 为 `YYYY-MM-DD`，`reminderAt` 为 `YYYY-MM-DDTHH:mm`。`repeatType` 取 `NONE`/`DAILY`/`WEEKLY`/`MONTHLY`/`YEARLY`，`repeatInterval` 为间隔（默认 1）。`steps` 为 `[{"title": "...", "completed": false}]` 数组，**全量替换语义**（与 Web 端一致）。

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
- 不含 OAuth：使用登录 JWT，token 过期后需重新登录并在客户端更新 header。
- 会话仅存内存，服务重启后客户端需重新 `initialize`（MCP 客户端会自动处理）。

## 安全说明

- `/mcp/**` 与 REST API 走同一套 Spring Security + JWT 过滤链，未登录请求在到达 MCP 逻辑前即被拒绝。
- 会话绑定 userId：即使 session id 泄露，其他用户的 token 也无法使用（返回 404）。
- 所有工具经 Service 层的 `CurrentUserService` 取当前用户，Agent 只能看到/操作自己的数据。
