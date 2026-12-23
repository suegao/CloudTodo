# CloudTodo API 文档

在线接口文档（Swagger UI）：[http://localhost:12313/swagger-ui.html](http://localhost:12313/swagger-ui.html)

先调用注册或登录接口获取 JWT，再点击 Swagger UI 右上角 **Authorize** 粘贴 token，即可在线调试 REST 接口。OpenAPI JSON 地址为 `/v3/api-docs`，需要 JWT；Swagger 静态页面可直接打开。API Key 仅限 MCP，不能用于本文档中的 REST 接口。

基础地址：`http://localhost:12313`（默认端口）。除认证接口外，所有请求都需要：

```
Authorization: Bearer <JWT>
```

JWT 通过 `/api/auth/register` 或 `/api/auth/login` 获取，默认 30 天有效。

> 另有 **API Key**（`ctk_` 前缀，长期有效），可经 `Authorization: Bearer ctk_...` 或 `X-Api-Key` 头携带，但**仅限 MCP 端点 `/mcp/**`**（见下方「API Key」与 [MCP.md](MCP.md)），访问 REST 接口返回 403。


## 数据存储规范（双 ID）

- 数据库内部主键 `id` 为 BIGINT 雪花 ID；`external_id` 为唯一 UUID 字符串。REST 路径、DTO、sync upsert 和响应中的 `id` 一律仍为 UUID，客户端协议不变。
- 物理列使用 `del/status/create_by/create_by_name/create_time/update_by/update_by_name/update_time/tenant_id`；软删除对应 `del`。任务标签关联表为 `todo_task_tag_rel(task_id, tag_id)`，BIGINT 联合主键。
- 审计时间实体中使用 `LocalDateTime`（UTC），DTO 继续使用 `Instant`，由 mapper 转换；`update_time` 保持非空以维持 LWW 水位线语义。
- Flyway H2/MySQL 脚本负责新库建表，运行环境 `ddl-auto: validate`，测试 `create-drop`。MySQL 凭据由 `MYSQL_HOST/MYSQL_PORT/MYSQL_DB/MYSQL_USER/MYSQL_PASSWORD` 提供。
- 多实例部署须用 `SNOWFLAKE_MACHINE_ID`（0-1023）分配不同机器号；未配置时仅适用于单实例开发环境。

## 认证

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/auth/register` | 注册 `{email, password, displayName}` → `{token, expiresAt, user}` |
| POST | `/api/auth/login` | 登录 `{email, password}` → `{token, expiresAt, user}` |
| GET | `/api/auth/me` | 当前用户信息 |
| GET | `/api/auth/crypto-key` | 认证加密公钥（仅启用加密时返回，否则 404） |

### 认证请求加密（可选）

`app.auth-crypto.enabled=false` 时保持明文协议不变。启用后，**仅** `POST /api/auth/login` 与 `POST /api/auth/register` 必须提交加密信封，原明文 JSON 统一返回 400；其余接口协议不变。

先请求 `GET /api/auth/crypto-key`，响应字段为 `keyId`、`algorithm`（`AES-256-GCM+RSA-OAEP-256`）、`publicKey`（PEM PKIX/X.509）、`publicKeyFingerprint`（`SHA-256:` + 公钥 DER 的 SHA-256 十六进制）、`issuedAt`、`expiresAt`（`Instant` ISO-8601）。客户端首次通过可信渠道核对指纹后采用 TOFU 缓存，后续指纹变化必须拒绝请求；TOFU 不能防御首次连接本身的中间人攻击。

信封示例（所有二进制字段均为 Base64）：

```json
{
  "version": 1,
  "keyId": "default",
  "algorithm": "AES-256-GCM+RSA-OAEP-256",
  "requestId": "客户端每次请求唯一 UUID",
  "timestamp": "2026-12-02T08:00:00Z",
  "path": "/api/auth/login",
  "iv": "12 字节随机 IV",
  "encryptedKey": "RSA-OAEP-SHA256/MGF1-SHA256 加密的 32 字节 AES 密钥",
  "ciphertext": "AES-256-GCM 密文",
  "authTag": "16 字节 GCM tag"
}
```

客户端生成 32 字节 AES 密钥、12 字节 IV，以公钥加密 AES 密钥，再加密业务 JSON。AAD 必须按 `keyId,requestId,timestamp,path` **字段顺序**序列化为紧凑 JSON 字节（时间戳为 `Instant` ISO 字符串），不得加入空格、换行或额外字段；`path` 必须与实际接口完全一致，否则拒绝跨接口重放。服务端校验时间戳偏移不超过 60 秒，并在解密成功后原子登记 `requestId`，120 秒内重复返回 400；业务参数校验或账号密码错误也会消耗该 requestId，重试必须换新 ID。

启用配置时 `public-key`（X.509）、`private-key`（PKCS#8）、`fingerprint` 必填，RSA 公私钥均须至少 2048 位且指纹必须匹配；PEM 可内联或用 `file:/绝对路径`。防重放 `replay-cache-type` 仅支持 `memory`，配置 `redis` 会启动失败，避免静默降级。登录另按来源 IP + 邮箱限制频率（默认 60 秒 20 次，429），失败后递增延迟（默认 500ms，最大 5 秒）；两项均可通过 `app.auth-crypto.rate-limit-*` / `failure-delay-millis` 调整，测试可关闭。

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
| DELETE | `/api/lists/{id}` | 删除（软删除，同步传播；任务保留但 `listId` 置空） |

清单 `color` 仅允许 `null`/空字符串/`#RGB`/`#RRGGBB`（3 或 6 位十六进制）；REST 非法值返回 400，sync 非法值进入 `conflicts`，不会写入数据库。

## 分组（文件夹）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/folders` | 我的分组 |
| POST | `/api/folders` | 新建 `{name, sortOrder?}` |
| PUT | `/api/folders/{id}` | 重命名 `{name, sortOrder?}` |
| DELETE | `/api/folders/{id}` | 删除分组（组内清单变为未分组，不删除清单；REST 与 sync 语义一致） |

## 标签

跨清单的用户级标签，一个任务可同时挂多个标签。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/tags` | 我的标签（不含已删除） |
| POST | `/api/tags` | 新建 `{name}`（同一用户下标签名唯一，重复返回 409） |
| PUT | `/api/tags/{id}` | 重命名 `{name}`（全量覆盖，撞名返回 409） |
| DELETE | `/api/tags/{id}` | 删除（软删除；任务上的引用保留但不再显示） |

## 习惯

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/habits?includeArchived=false` | 当前用户的习惯；默认隐藏已归档 |
| POST | `/api/habits` | 新建 `{id?, name, icon?, color?}`，`id` 可由客户端生成 |
| GET | `/api/habits/{id}` | 习惯详情 |
| PUT | `/api/habits/{id}` | 全量更新 `{name, icon?, color?, archived}`；`archived=true` 归档，`false` 恢复 |
| GET | `/api/habits/{id}/checkins` | 该习惯全部未删除打卡记录 |
| PUT | `/api/habits/{id}/checkins/{date}` | 幂等设置某天打卡 `{id?, completed}`；`date=YYYY-MM-DD` |

习惯字段：`{id, name, icon, color, archived, deleted, createdAt, updatedAt}`。颜色仅允许 `null`/空字符串/`#RGB`/`#RRGGBB`；`name` 1–128 字符、`icon` 最长 32 字符（REST 与 sync 一致，超限在 sync 中进 `conflicts`，不会让整批 push 失败）。

打卡字段：`{id, habitId, checkinDate, completed, checkedAt, deleted, createdAt, updatedAt}`。同一习惯同一天只有一条记录；取消打卡将 `completed=false`、`checkedAt=null`，不物理删除。服务端在未传 `id` 时按 `habit:<habitId>:<yyyy-MM-dd>` 生成确定性 UUID，客户端可使用相同算法避免离线重复。已归档习惯不能新增打卡。

## 专注记录

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/focus/sessions?from=&to=&taskId=` | 查询日期区间内的专注记录；`from/to` 必填，`taskId` 可选 |
| POST | `/api/focus/sessions` | 保存一条已结束的专注记录 |

专注字段：`{id, taskId?, taskTitle, focusDate, startedAt, endedAt, plannedDurationSeconds, actualDurationSeconds, status, deleted, createdAt, updatedAt}`。

- `status`：`COMPLETED`（自然完成）/ `STOPPED`（提前结束）。
- `plannedDurationSeconds`：60–7200；`actualDurationSeconds`：0–86400；`endedAt >= startedAt`。
- `taskId` 可为空；服务端保存任务标题快照，任务后续删除或彻底清除不影响历史记录。
- 活动计时器由客户端本地维护，不参与同步；只有已结束记录进入 REST/sync。

## 任务

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/tasks?view=&listId=&tagId=&priority=&q=&completed=&from=&to=` | 任务查询（`view=calendar` 需 `from`/`to`；`q` 搜索标题和备注，`%`/`_`/`!` 按字面匹配；支持清单、标签、优先级、日期范围、完成状态过滤） |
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
| PUT | `/api/tasks/reorder` | 手动排序 `[id, ...]`，严格按传入顺序写入 `sortOrder` |
| POST | `/api/tasks/batch` | 批量操作，见下方「批量操作」 |
| DELETE | `/api/tasks/completed` | 清除已完成 |
| GET | `/api/tasks/suggestions` | 我的一天“建议”（重要或截止已到且未加入） |

`view` 取值：`myday`（我的一天）/ `important`（重要）/ `planned`（已计划）/ `all`（所有）/ `completed`（已完成）/ `trash`（回收站，仅 `deleted=true && purged=false`）/ `calendar`（日历区间，需 `from`+`to`，YYYY-MM-DD 闭区间）。日历视图同样尊重 `listId`、`tagId`、`q`、`priority`、`completed`；未传 `completed` 时包含已完成。

默认 `sort=smart`，排序依次为：未完成优先 → 我的一天/今日到期/逾期 → 优先级降序 → `dueDate`（空最后）→ `createdAt`。其他可选值：`due`、`importance`、`alpha`、`created`、`manual`。日历视图未传 `sort` 时按截止日期、任务时间、创建时间排序。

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
  "priority": "NONE | LOW | MEDIUM | HIGH",
  "myDayDate": "2026-11-19",
  "completed": false,
  "deleted": false,
  "purged": false,
  "repeatType": "NONE | DAILY | WEEKLY | MONTHLY | YEARLY",
  "repeatInterval": 1,
  "repeatWeekdays": "1,3,5",
  "repeatDayOfMonth": 31,
  "repeatUntil": "2026-12-31",
  "repeatCount": 12,
  "repeatOccurrence": 1,
  "sortOrder": 10.0,
  "tagIds": ["标签 id", "可多个"],
  "steps": [{ "id": "可选", "title": "步骤", "completed": false, "deleted": false, "sortOrder": 0 }]
}
```

- `priority`：`NONE/LOW/MEDIUM/HIGH`，数据库字符串存储，默认 `NONE`。
- `important` 为兼容/派生字段：`priority=HIGH` 时恒为 `true`；未提供 `priority` 且旧字段 `important=true` 时按 `HIGH`；一旦提供 `priority`，以它为准并同步 `important`。
- `repeatWeekdays`：逗号分隔 ISO 星期数字 `1=周一 ... 7=周日`，可空；`repeatDayOfMonth` 为每月指定日 `1-31`，可空。
- `repeatUntil`：重复结束日期（含当天），可空；`repeatCount`：总出现次数（含当前这一次），可空；`repeatOccurrence`：当前第几次，从 `1` 开始，默认 `1`。
- `purged`：彻底清除标记。回收站和同步客户端按 `deleted && !purged` 过滤；已清除记录仍参与同步，但不可恢复或复活。
- `dueTime`/`dueEndTime`：任务时间（HH:mm，结束需晚于开始，服务端不强制校验）。`dueTime` 空 = 全天任务；二者独立于 `reminderAt`（提醒时刻，到点通知用）。创建/更新传 null 即清除。
- `tagIds`：任务关联的标签 id 列表（全量替换语义）。创建/更新传 null 表示不修改标签，传空数组表示清空所有标签；引用不属于当前用户或不存在的标签返回 404。
- 除 `repeatUntil` 外，日期字段入参为宽松字符串（"2026-11-19" / "2026-11-19T09:00"）；`repeatUntil` 使用 ISO 日期 `YYYY-MM-DD`。时间字段入参为宽松字符串（"15:00" / "15:00:00"），响应输出 `HH:mm`。

响应为 `TaskDto`，内联 `steps` 与 `attachmentCount`，并包含 `createdAt/updatedAt/deleted/purged` 及上述优先级、重复字段。

### 重复规则

- 未提供新重复字段时，回退旧 `repeatType + repeatInterval` 规则。
- `WEEKDAYS` 是兼容别名，REST 与 sync 都统一映射为 `repeatType=DAILY`、`repeatWeekdays=1,2,3,4,5`。
- `DAILY`：默认每 `repeatInterval` 天；`repeatWeekdays=1,2,3,4,5` 表示工作日，指定星期时按周周期推进。
- `WEEKLY`：未指定星期时每 `repeatInterval` 周；指定 `repeatWeekdays` 时按每周指定星期推进。
- `MONTHLY`：使用 `repeatDayOfMonth`；未指定则沿用截止日期所在日。目标月份没有该日时取月末。
- `YEARLY`：沿用截止日期的月、日；闰日次年不存在时取 2 月 28 日。
- 月/年重复首次生成下一次时会把原日号固化到 `repeatDayOfMonth`，避免 `31 -> 28 -> 28` 或闰日 `29 -> 28 -> 28` 漂移；后续闰年会恢复 2 月 29 日。
- 完成态转换（REST create/complete、PUT update、sync push）共用同一服务，只生成下一次出现，不补生成所有错过项；`repeatUntil` 或 `repeatCount` 达到结束条件后不再生成。
- 完成幂等由任务行悲观锁、内部 `repeatSourceId` 唯一约束/存在性校验共同保证；并发 complete/sync 以及 `complete -> reopen -> complete` 都不会重复生成。`repeatSourceId` 是服务端内部字段，不进入 DTO/sync 协议。
- 下一次任务重置步骤完成状态，`repeatOccurrence + 1`，提醒按相对原截止日期的偏移平移到下一次。

重复字段 null 语义：

- REST PUT 为全量覆盖：`repeatWeekdays/repeatDayOfMonth/repeatUntil/repeatCount` 传 null 表示清除；`repeatOccurrence` 缺失/null 按 `1`；`repeatType` 缺失/null 为 `NONE`，`repeatInterval` 缺失/null/<=0 按 `1`。
- sync 对已有未删除任务：`repeatOccurrence` 缺失/null 保留原值，新建任务默认 `1`；`repeatWeekdays/repeatDayOfMonth/repeatUntil/repeatCount` 传 null 表示清除并分别回退旧日期规则/取消结束限制；`repeatType` 缺失/null 为 `NONE`，`repeatInterval` 缺失/null/<=0 按 `1`。`WEEKDAYS` 别名优先强制标准工作日星期。

### 批量操作

```
POST /api/tasks/batch
{
  "ids": ["任务 id", "可多个"],
  "action": "COMPLETE | REOPEN | DELETE | MOVE | ADD_TAG | REMOVE_TAG | SET_PRIORITY",
  "listId": "MOVE 可选；null 表示移到未归类",
  "tagIds": ["ADD_TAG / REMOVE_TAG 使用"],
  "priority": "SET_PRIORITY 必填"
}
```

返回 `{ok: true, count: 实际处理条数}`。只处理当前用户未删除的任务；未知 id 和其他用户 id 被忽略。重复任务 `COMPLETE` 与单个完成共用重复服务，只生成下一次。

### 删除级联语义

REST 与 sync 保持一致：删除分组时把其清单的 `folderId` 置空；删除清单时把其任务的 `listId` 置空。相关实体通过 JPA auditing 更新 `updatedAt`，可被后续 sync pull 拉取。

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

`StepDto` 包含 `deleted`；sync pull 的顶层 `steps[]` 与任务内联 `steps[]` 都会返回该标记。已彻底清除（`purged=true`）的任务不能新增、修改或经 sync 激活步骤，也不能上传附件；相关写入返回 404 或进入 `conflicts`。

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
- 返回 `{serverTime, lists[], folders[], tags[], tasks[], steps[], attachments[], habits[], habitCheckins[], focusSessions[]}`，含软删除实体。
- 客户端保存 `serverTime` 作为下次拉取的水位线。

### 推送本地变更

```
POST /api/sync/push
{
  "folders": [{ "id", "name", "sortOrder", "deleted", "updatedAt" }],
  "lists":  [{ "id", "name", "deleted", "updatedAt", "folderId", "color", "icon" }],
  "tags":   [{ "id", "name", "deleted", "updatedAt" }],
  "tasks":  [{ "id", "listId", "title", "notes", "dueDate", "dueTime", "dueEndTime", "reminderAt",
               "important", "priority", "myDayDate", "completed", "repeatType", "repeatInterval",
               "repeatWeekdays", "repeatDayOfMonth", "repeatUntil", "repeatCount", "repeatOccurrence",
               "sortOrder", "tagIds", "deleted", "purged", "updatedAt" }],
  "steps":  [{ "id", "taskId", "title", "completed", "sortOrder", "deleted", "updatedAt" }],
  "habits": [{ "id", "name", "icon", "color", "archived", "deleted", "updatedAt" }],
  "habitCheckins": [{ "id", "habitId", "checkinDate", "completed", "checkedAt", "deleted", "updatedAt" }],
  "focusSessions": [{ "id", "taskId", "focusDate", "startedAt", "endedAt",
                     "plannedDurationSeconds", "actualDurationSeconds", "status", "deleted", "updatedAt" }]
}
```

- 采用**客户端生成 UUID 主键**，服务端按 id upsert（folders 先于 lists、**tags 先于 tasks** 处理；habits 先于 habitCheckins；focusSessions 在 tasks 之后处理：任务/习惯引用必须已存在，否则该条进 `conflicts`）。
- **LWW**：所有 upsert（folder/list/tag/task/step/habit/habit_checkin/focus_session）必须携带 `updatedAt`；缺失时该条进入 `conflicts`（reason: `updatedAt 不能为空`）。`updatedAt` 不早于服务端版本才接受，否则该条进入 `conflicts`，客户端重新拉取服务端版本。
- **兼容性**：旧客户端请求可省略 `habits/habitCheckins/focusSessions`，服务端按空数组处理；旧客户端会忽略新响应字段。
- **push 水位线**：响应 `serverTime` 取本次 push 开始时刻（应用任何变更之前），不是结束时刻；客户端保存后立即 pull 该水位线，必须能拿到本次 push 生成的重复 occurrence 或其他变更。
- **删除墓碑清单引用**：任务 `deleted=true` 且未携带 `listId` 时保留原有效清单；仅显式携带的 `listId` 不存在/已删除，或原清单已不存在/已删除时才清空。
- **优先级兼容**：任务上报提供 `priority` 时以它为准并同步 `important`；未提供且旧 `important=true` 时按 `HIGH`，否则为 `NONE`。
- **重复兼容**：`repeatWeekdays/repeatDayOfMonth/repeatUntil/repeatCount/repeatOccurrence` 进入同步协议；新重复字段缺失时回退旧 `repeatType + repeatInterval`。任务未完成 -> 完成的同步转换与 REST 共用重复服务，只生成下一次。
- **标签唯一性**：sync 创建或重命名标签时，同样校验同一用户下未删除标签名唯一；撞名条目进入 `conflicts`。
- **删除级联**：sync 删除分组会清除其清单的 `folderId`，删除清单会清除其任务的 `listId`；相关实体的 `updatedAt` 自动更新并可被 pull 拉取。
- 返回 `{serverTime, conflicts: [{type, id, reason}]}`；`type` 可能为 `folder/list/tag/task/step/habit/habit_checkin/focus_session`。
- **习惯与打卡**：归档习惯不能新增打卡；同一习惯同一天只能有一条打卡记录，冲突 id 进入 `conflicts`。
- **专注记录**：关联任务必须属于当前用户且未删除；任务标题快照由服务端填写。
- 已彻底清除（purged）的任务：pull 返回 `deleted=true, purged=true`；push 可传播 `purged`，但未带 `deleted=true` 且试图复活的条目进入 `conflicts`（reason: 任务已彻底删除）。回收站客户端按 `deleted && !purged` 过滤。

## 数据规范（软删除与审计字段）

- **软删除**：所有表带 `deleted` 标记，删除操作只打标记并经同步传播，数据不物理清除；任务「彻底清除」仅追加 `purged` 标记，附件物理文件随之删除以回收存储。习惯归档使用 `archived`，不是删除。
- **旧优先级回填**：服务启动时执行可重复的安全回填，仅把 `important=true` 且 `priority` 为 `NULL/NONE` 的旧任务升级为 `HIGH`，不覆盖已显式设置的 `LOW/MEDIUM/HIGH`。
- **审计字段**：所有表由服务端自动填充 `createdBy/createdAt/updatedBy/updatedAt`。创建人/修改人为当前登录用户 ID；注册建号等无认证上下文的系统写库默认填 `SYSTEM`。
- `createdBy/updatedBy` **仅落库**：不出现在任何 REST/MCP 响应中，也不接受客户端提交。`createdAt/updatedAt` 由服务端填充并在各实体响应/pull 中返回；其中 `updatedAt` 是同步协议接受的 LWW 水位线字段。

## 会员、订单与兑换（`/api/billing`）

商业化模块按 `cloudtodo.deploy-mode` 分两种模式：

| 模式 | 取值 | 权益判定 | 附件配额 |
|---|---|---|---|
| 自部署（默认） | `self-hosted` | 实例存在 `ACTIVE` License 即解锁 MCP/API Key | 不限 |
| 官方云运营 | `saas` | `user_entitlements.pro_lifetime=true` 解锁 MCP/API Key | 免费额度 + `CLOUD_SUB` 套餐扩容 |

阈值由 `cloudtodo.commercial.free-storage-quota-bytes`（默认 100MB）控制。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/billing/entitlement` | 当前用户权益、存储用量、License 列表 |
| GET | `/api/billing/products` | 在售商品（按价格升序） |
| GET | `/api/billing/orders` | 我的订单 |
| POST | `/api/billing/orders` | 创建支付订单 `{productId, channel?}`（当前仅 `VIBEPAY`） |
| POST | `/api/billing/redeem` | 核销兑换码 `{code}`，返回 `{order, entitlement}` |
| POST | `/api/billing/webhook/vibepay` | 支付宝异步通知（免登录，RSA2 验签） |

`EntitlementDto` 关键字段：`deployMode / proLifetime / cloudActive / cloudExpireAt / storageQuotaEnforced /
storageUsedBytes / storageQuotaBytes / storageExceeded / vibepayEnabled / enabledFeatures[] / licenses[]`。

行为约定：

- **下单幂等**：同用户 + 同商品在 `pendingOrderReuseMinutes`（默认 5 分钟）内的未支付订单会被复用，仅重新生成支付链接，不产生新订单。
- **订单超时**：待支付订单超过 `pendingOrderExpireMinutes`（默认 120 分钟）由定时任务置为 `CLOSED`。
- **回调幂等**：`PENDING -> PAID` 加悲观锁；重复回调直接返回已支付订单，不重复叠加有效期、不重复签发 License；金额与订单不一致直接拒绝。
- **回调响应**：成功返回 `200 success`；任何失败（渠道未启用、验签失败、订单异常）返回 `200 failure`，由网关按协议重试。
- **MCP 门禁**：非 Pro 用户访问 `/mcp/**` 返回 `403 PRO_REQUIRED`；已停用账号一律 `403 ACCOUNT_DISABLED`。
- **附件配额**：超限仅拦截新上传（`403 STORAGE_QUOTA_EXCEEDED`），列表/下载/删除不受影响；配额校验对用户权益行加悲观锁，避免并发上传突破上限。

## 管理后台（`/api/admin`）

独立鉴权：使用**独立密钥**签发的 JWT（`scope=admin`），与 C 端令牌互不通用；命中 `/api/admin/**` 时由独立安全链处理。

认证方式（二者皆可）：

1. 登录响应写入 **HttpOnly + SameSite=Strict** 的会话 Cookie `ct_admin_token`（`path=/api/admin`），浏览器端无需接触令牌；
2. `Authorization: Bearer <token>`（脚本/联调），登录响应体仍返回 `token` 与 `expiresAt`。

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/admin/auth/login` | 管理员登录（受 IP+账号窗口限流保护） |
| POST | `/api/admin/auth/logout` | 清除会话 Cookie（204） |
| GET | `/api/admin/auth/me` | 当前管理员 |
| GET | `/api/admin/capabilities` | 按部署模式下发菜单与能力清单 |
| GET | `/api/admin/dashboard/overview` | 看板统计（用户/订单/营收/License/存储） |
| GET | `/api/admin/users` | 用户分页检索（`keyword/enabled/proOnly/page/size`） |
| PUT | `/api/admin/users/{id}/status` | 启用/停用 `{enabled}` |
| PUT | `/api/admin/users/{id}/entitlement` | 手工调权 `{proLifetime?, issueLicenseIfPro?, extendCloudDays?, storageQuotaBytes?, clearCloud?}` |
| GET | `/api/admin/orders` | 订单检索（`keyword/payStatus/channel/page/size`） |
| POST | `/api/admin/orders/manual` | 手动补单并发权 `{userId, productId, amountCents?, remark?}` |
| POST | `/api/admin/orders/{id}/mark-paid` | 标记已支付并结算 `{channelTradeNo?, remark?}` |
| POST | `/api/admin/orders/{id}/refund` | 退款 `{remark?, offline?}` |
| GET/POST/PUT | `/api/admin/products`、`/api/admin/products/{id}` | 商品 SKU 管理 |
| GET/POST | `/api/admin/redeem-codes`、`/batch`、`/{id}/void` | 兑换码检索 / 批量生成（≤500） / 作废 |
| GET/POST | `/api/admin/licenses`、`/{id}/unbind`、`/{id}/revoke` | License 检索 / 强制解绑 / 吊销 |

退款语义（重要）：

- `offline=false`（默认）：调用渠道原路退款（`alipay.trade.refund`），**渠道成功后才**置 `REFUNDED`、回收权益、吊销 License；
- 渠道不支持在线退款 → `409 PAYMENT_REFUND_UNSUPPORTED`，提示先线下退款再用 `offline=true` 提交；
- 渠道退款失败 → `502 PAYMENT_REFUND_FAILED`，订单保持 `PAID`，可重试；
- `offline=true`：登记为线下退款（兑换码/手动补单/微信转账场景），跳过渠道调用。

审计：退款、补单、标记已付、调权、封禁、商品变更、License 解绑/吊销、兑换码生成/核销/作废都会写入
`admin_audit_logs`（操作者类型/ID/名称、动作、目标、详情），供对账与追责。

## 错误格式

```json
{ "timestamp": "...", "status": 400, "error": "Bad Request", "code": "PRO_REQUIRED", "message": "标题: 任务标题不能为空", "path": "/api/tasks" }
```

`code` 仅在命中业务错误码时出现（`PRO_REQUIRED` / `STORAGE_QUOTA_EXCEEDED` / `ACCOUNT_DISABLED` /
`PAYMENT_UNAVAILABLE` / `PAYMENT_REFUND_UNSUPPORTED` / `PAYMENT_REFUND_FAILED`），其余场景保持旧响应结构不变。
