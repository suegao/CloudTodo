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
| DELETE | `/api/keys/{id}` | 吊销（软删除，立即生效，记录保留）→ 204 |

- 每用户最多 10 个有效 Key（不含已吊销），超出返回 409；吊销他人的 id 返回 404。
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

## 标签

跨清单的用户级标签，一个任务可同时挂多个标签。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/tags` | 我的标签（不含已删除） |
| POST | `/api/tags` | 新建 `{name}`（同一用户下标签名唯一，重复返回 409） |
| PUT | `/api/tags/{id}` | 重命名 `{name}`（全量覆盖，撞名返回 409） |
| DELETE | `/api/tags/{id}` | 删除（软删除；任务上的引用保留但不再显示） |

## 任务

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/tasks?view=&listId=&tagId=&q=&completed=&from=&to=` | 任务查询（`view=calendar` 需 `from`/`to`；`tagId` 按标签过滤） |
| POST | `/api/tasks` | 创建 |
| GET | `/api/tasks/{id}` | 详情 |
| PUT | `/api/tasks/{id}` | 更新（全量字段） |
| DELETE | `/api/tasks/{id}` | 删除（软删除） |
| POST | `/api/tasks/{id}/complete` | 完成（重复任务自动生成下一次） |
| POST | `/api/tasks/{id}/reopen` | 重新打开 |
| POST | `/api/tasks/{id}/restore` | 从回收站恢复（连同步骤） |
| DELETE | `/api/tasks/{id}/permanent` | 彻底清除（标记清除：任务/步骤/附件记录软删除保留，附件物理文件删除；任务移出回收站且不可恢复） |
| POST | `/api/tasks/{id}/my-day?date=` | 加入我的一天（默认今天） |
| DELETE | `/api/tasks/{id}/my-day` | 移出我的一天 |
| PUT | `/api/tasks/reorder` | 手动排序 `[id, ...]` |
| DELETE | `/api/tasks/completed` | 清除已完成 |
| GET | `/api/tasks/suggestions` | 我的一天“建议”（重要或截止已到且未加入） |

`view` 取值：`myday`（我的一天）/ `important`（重要）/ `planned`（已计划）/ `all`（所有）/ `completed`（已完成）/ `trash`（回收站）/ `calendar`（日历区间，需 `from`+`to`，YYYY-MM-DD 闭区间，含已完成，按截止日期+任务时间排序）。

任务字段：

```json
{
  "id": "可选，客户端生成的 UUID；不传则由服务端生成",
  "listId": "所属清单 id，可为空",
  "title": "标题",
  "notes": "备注",
  "dueDate": "2026-11-19",
  "dueTime": "15:00",
  "dueEndTime": "17:00",
  "reminderAt": "2026-11-19T09:00",
  "important": false,
  "myDayDate": "2026-11-19",
  "completed": false,
  "repeatType": "NONE | DAILY | WEEKLY | MONTHLY | YEARLY",
  "repeatInterval": 1,
  "sortOrder": 10.0,
  "tagIds": ["标签 id", "可多个"],
  "steps": [{ "id": "可选", "title": "步骤", "completed": false, "sortOrder": 0 }]
}
```

- `dueTime`/`dueEndTime`：任务时间（HH:mm，结束需晚于开始，服务端不强制校验）。`dueTime` 空 = 全天任务；二者独立于 `reminderAt`（提醒时刻，到点通知用）。创建/更新传 null 即清除。
- `tagIds`：任务关联的标签 id 列表（全量替换语义）。创建/更新传 null 表示不修改标签，传空数组表示清空所有标签；引用不属于当前用户或不存在的标签返回 404。
- 时间字段入参为宽松字符串（"15:00" / "15:00:00"），响应输出 `HH:mm`。

响应为 `TaskDto`，内联 `steps` 与 `attachmentCount`，并包含 `createdAt/updatedAt/deleted`。

### 快速添加智能语法

```
POST /api/tasks/parse-smart   { "text": "明天下午3点开会 #工作 @项目排期 ! 每周三" }
```

解析并返回 `{title, dueDate, dueTime, reminderAt, important, repeatType, repeatInterval, listName, tagNames, myDay}`，不创建任务。支持的语法：

| 语法 | 说明 |
|---|---|
| 今天 / 明天 / 后天 / 大后天 / N天后 | 截止日期 |
| 周五 / 星期天 / 下周三 | 截止日期（即将到来的星期几；每周三同时设置重复） |
| 11月25日 / 11/25 | 截止日期（已过则顺延明年） |
| 9:30 / 9点 / 下午3点 | 任务时间（落 `dueTime`，不自动设置提醒；无截止日期默认今天，已过则顺延明天） |
| 每天 / 每周 / 每月 / 每年 | 重复规则 |
| `!` 或 `！` | 重要 |
| 我的一天 | 加入我的一天 |
| `#标签名` | 任务标签（可写多个） |
| `@清单名` | 按名称匹配清单 |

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
- 返回 `{serverTime, lists[], folders[], tags[], tasks[], steps[], attachments[]}`，含软删除实体。
- 客户端保存 `serverTime` 作为下次拉取的水位线。

### 推送本地变更

```
POST /api/sync/push
{
  "folders": [{ "id", "name", "sortOrder", "deleted", "updatedAt" }],
  "lists":  [{ "id", "name", "deleted", "updatedAt", "folderId", "color", "icon" }],
  "tags":   [{ "id", "name", "deleted", "updatedAt" }],
  "tasks":  [{ "id", "listId", "title", "notes", "dueDate", "dueTime", "dueEndTime", "reminderAt", "important",
               "myDayDate", "completed", "repeatType", "repeatInterval", "sortOrder", "tagIds",
               "deleted", "updatedAt" }],
  "steps":  [{ "id", "taskId", "title", "completed", "sortOrder", "deleted", "updatedAt" }]
}
```

- 采用**客户端生成 UUID 主键**，服务端按 id upsert（folders 先于 lists、**tags 先于 tasks** 处理：任务引用的标签必须已存在，否则该任务进 `conflicts`）。
- **LWW**：`updatedAt` 不早于服务端版本才接受；否则该条进入 `conflicts`，客户端重新拉取服务端版本。
- 返回 `{serverTime, conflicts: [{type, id, reason}]}`。
- 已彻底清除（purged）的任务：push 未带 `deleted=true` 的上报进入 `conflicts`（reason: 任务已彻底删除），防止其他端复活。

## 数据规范（软删除与审计字段）

- **软删除**：所有表带 `deleted` 标记，删除操作只打标记并经同步传播，数据不物理清除；任务「彻底清除」仅追加 `purged` 标记，附件物理文件随之删除以回收存储。
- **审计字段**：所有表由服务端自动填充 `createdBy/createdAt/updatedBy/updatedAt`。创建人/修改人为当前登录用户 ID；注册建号等无认证上下文的系统写库默认填 `SYSTEM`。
- 审计字段**仅落库**：不出现在任何 REST/MCP 响应中，也不接受客户端在同步 push 时提交（同步协议不变）。

## 错误格式

```json
{ "timestamp": "...", "status": 400, "error": "Bad Request", "message": "标题: 任务标题不能为空", "path": "/api/tasks" }
```
