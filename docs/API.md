# CloudTodo API 文档

基础地址：`http://localhost:8080`（默认端口）。除认证接口外，所有请求都需要：

```
Authorization: Bearer <JWT>
```

JWT 通过 `/api/auth/register` 或 `/api/auth/login` 获取，默认 30 天有效。

> 另有 **API Key**（`ctk_` 前缀，长期有效），可经 `Authorization: Bearer ctk_...` 或 `X-Api-Key` 头携带，但**仅限 MCP 端点 `/mcp/**`**（见下方「API Key」与 [MCP.md](MCP.md)），访问 REST 接口返回 403。

## 认证

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/auth/register` | 注册 `{email, password, displayName}` → `{token, expiresAt, user}` |
| POST | `/api/auth/login` | 登录 `{email, password}` → `{token, expiresAt, user}` |
| GET | `/api/auth/me` | 当前用户信息 |

## API Key（MCP 专用凭据）

Web 端侧边栏「🔑 API Key 管理」提供可视化操作，对应接口如下。仅登录 JWT 可调用；Key 长期有效、仅限 `/mcp/**`，吊销立即生效。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/keys` | 我的 Key 列表 `[{id, name, keyPrefix, createdAt, lastUsedAt}]`，**不含完整 key** |
| POST | `/api/keys` | 新建 `{name}`（必填，≤128）→ 201 `{id, name, key, keyPrefix, createdAt}`，完整 `key` **仅此一次返回** |
| DELETE | `/api/keys/{id}` | 吊销（立即生效）→ 204 |

- 每用户最多 10 个，超出返回 409；吊销他人的 id 返回 404。
- 服务端只存 SHA-256 哈希，明文不落库；`lastUsedAt` 为最近一次 MCP 认证时间（约 10 分钟节流更新）。

## 清单

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/lists` | 我的清单（不含已删除） |
| POST | `/api/lists` | 新建 `{name, folderId?, color?, icon?}` |
| PUT | `/api/lists/{id}` | 更新 `{name, folderId?, color?, icon?}`（全量覆盖） |
| DELETE | `/api/lists/{id}` | 删除（软删除，同步传播） |

## 分组（文件夹）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/folders` | 我的分组 |
| POST | `/api/folders` | 新建 `{name, sortOrder?}` |
| PUT | `/api/folders/{id}` | 重命名 `{name, sortOrder?}` |
| DELETE | `/api/folders/{id}` | 删除分组（组内清单变为未分组，不删除清单） |

## 任务

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/tasks?view=&listId=&q=&completed=` | 任务查询 |
| POST | `/api/tasks` | 创建 |
| GET | `/api/tasks/{id}` | 详情 |
| PUT | `/api/tasks/{id}` | 更新（全量字段） |
| DELETE | `/api/tasks/{id}` | 删除（软删除） |
| POST | `/api/tasks/{id}/complete` | 完成（重复任务自动生成下一次） |
| POST | `/api/tasks/{id}/reopen` | 重新打开 |
| POST | `/api/tasks/{id}/restore` | 从回收站恢复（连同步骤） |
| DELETE | `/api/tasks/{id}/permanent` | 彻底删除（不可恢复，含附件文件） |
| POST | `/api/tasks/{id}/my-day?date=` | 加入我的一天（默认今天） |
| DELETE | `/api/tasks/{id}/my-day` | 移出我的一天 |
| PUT | `/api/tasks/reorder` | 手动排序 `[id, ...]` |
| DELETE | `/api/tasks/completed` | 清除已完成 |
| GET | `/api/tasks/suggestions` | 我的一天“建议”（重要或截止已到且未加入） |

`view` 取值：`myday`（我的一天）/ `important`（重要）/ `planned`（已计划）/ `all`（所有）/ `completed`（已完成）/ `trash`（回收站）。

任务字段：

```json
{
  "id": "可选，客户端生成的 UUID；不传则由服务端生成",
  "listId": "所属清单 id，可为空",
  "title": "标题",
  "notes": "备注",
  "dueDate": "2026-11-19",
  "reminderAt": "2026-11-19T09:00",
  "important": false,
  "myDayDate": "2026-11-19",
  "completed": false,
  "repeatType": "NONE | DAILY | WEEKLY | MONTHLY | YEARLY",
  "repeatInterval": 1,
  "sortOrder": 10.0,
  "steps": [{ "id": "可选", "title": "步骤", "completed": false, "sortOrder": 0 }]
}
```

响应为 `TaskDto`，内联 `steps` 与 `attachmentCount`，并包含 `createdAt/updatedAt/deleted`。

### 快速添加智能语法

```
POST /api/tasks/parse-smart   { "text": "明天下午3点开会 #工作 ! 每周三" }
```

解析并返回 `{title, dueDate, reminderAt, important, repeatType, repeatInterval, listName, myDay}`，不创建任务。支持的语法：

| 语法 | 说明 |
|---|---|
| 今天 / 明天 / 后天 / 大后天 / N天后 | 截止日期 |
| 周五 / 星期天 / 下周三 | 截止日期（即将到来的星期几；每周三同时设置重复） |
| 11月25日 / 11/25 | 截止日期（已过则顺延明年） |
| 9:30 / 9点 / 下午3点 | 提醒时间（今天已过则顺延明天） |
| 每天 / 每周 / 每月 / 每年 | 重复规则 |
| `!` 或 `！` | 重要 |
| 我的一天 | 加入我的一天 |
| `#清单名` | 按名称匹配清单 |

## 步骤

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/tasks/{taskId}/steps` | 步骤列表 |
| POST | `/api/tasks/{taskId}/steps` | 新增步骤 `{title, completed?, sortOrder?}` |
| PUT | `/api/steps/{id}` | 更新步骤 |
| DELETE | `/api/steps/{id}` | 删除步骤（软删除） |

## 附件（本地存储 / MinIO 对象存储）

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/tasks/{taskId}/attachments` | 上传（multipart，字段名 `file`） |
| GET | `/api/tasks/{taskId}/attachments` | 附件列表 |
| GET | `/api/attachments/{id}/download` | 下载（流式） |
| DELETE | `/api/attachments/{id}` | 删除（软删除 + 物理文件删除） |

- 本地存储：`download` 流式返回；附件落盘在 `storage.local.root-path`（默认 `./data/uploads`）。
- MinIO：上传/列表响应带 `downloadUrl`（7 天有效预签名 URL），也可走后端代理下载。
- 当前模式：`GET /api/system/storage-info` → `{"storageType": "LOCAL"|"MINIO", ...}`。

## 多端同步

### 拉取变更

```
GET /api/sync/changes?since=2026-11-19T10:00:00Z
```

- `since` 为空/`epoch` 时全量拉取。
- 返回 `{serverTime, lists[], folders[], tasks[], steps[], attachments[]}`，含软删除实体。
- 客户端保存 `serverTime` 作为下次拉取的水位线。

### 推送本地变更

```
POST /api/sync/push
{
  "folders": [{ "id", "name", "sortOrder", "deleted", "updatedAt" }],
  "lists":  [{ "id", "name", "deleted", "updatedAt", "folderId", "color", "icon" }],
  "tasks":  [{ "id", "listId", "title", "notes", "dueDate", "reminderAt", "important",
               "myDayDate", "completed", "repeatType", "repeatInterval", "sortOrder",
               "deleted", "updatedAt" }],
  "steps":  [{ "id", "taskId", "title", "completed", "sortOrder", "deleted", "updatedAt" }]
}
```

- 采用**客户端生成 UUID 主键**，服务端按 id upsert（folders 先于 lists 处理）。
- **LWW**：`updatedAt` 不早于服务端版本才接受；否则该条进入 `conflicts`，客户端重新拉取服务端版本。
- 返回 `{serverTime, conflicts: [{type, id, reason}]}`。

## 错误格式

```json
{ "timestamp": "...", "status": 400, "error": "Bad Request", "message": "标题: 任务标题不能为空", "path": "/api/tasks" }
```
