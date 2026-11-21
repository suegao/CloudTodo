# CloudTodo 工作区说明（给 AI Agent）

微软 To Do 风格跨平台待办应用，单仓库三部分：Spring Boot 后端（内托管 Web SPA）、Android 端、文档。注释/文档/UI 文案均为中文，新增内容保持一致。

## 常用命令

```bash
# 后端（Java 17 + Maven，默认 MySQL（127.0.0.1:3306/cloudtodo），端口 8080）
cd backend && mvn spring-boot:run     # 启动（连接参数用 MYSQL_* 环境变量覆盖）
cd backend && mvn test                # 全量测试（单元 + MockMvc 集成，测试固定用 H2 内存库）
cd backend && mvn package             # 打包 target/cloudtodo-backend-1.0.0.jar
SPRING_PROFILES_ACTIVE=h2 mvn spring-boot:run   # 切回 H2 零依赖模式（文件库 ./data/cloudtodo-db）

# Android（Kotlin + Compose，Gradle 8.8，minSdk 26 / target 35）
cd android && ./gradlew assembleDebug       # 产出 app/build/outputs/apk/debug/
cd android && ./gradlew testDebugUnitTest   # JVM 单元测试（目前仅 CloudTodoUnitTest.kt）

# Web 端无构建步骤：直接改 backend/src/main/resources/static/（原生 JS，无框架/依赖）
```

## 目录与架构边界

- `backend/src/main/java/com/cloudtodo/`：controller → service → repository 分层；entity 为 JPA 实体，dto 为出入参；全局用 Lombok（`@RequiredArgsConstructor` 构造注入），不要写手写构造器/getter。
- `backend/.../storage/`：`StorageService` 抽象 + 本地/MinIO 双实现，由 `STORAGE_TYPE` 环境变量切换；改附件逻辑必须同时兼顾两种实现。
- `backend/.../mcp/`：内置 MCP 服务端（Streamable HTTP，`POST /mcp`，JSON-RPC 2.0，复用 Web 端 JWT）；7 个工具在 `McpToolHandlers`，新增工具须同步更新 `docs/MCP.md`。
- `backend/.../static/`：Web SPA，全部逻辑集中在单文件 `js/app.js`（约 1300 行）。
- `android/app/src/main/java/com/cloudtodo/android/`：手工 DI（`ServiceLocator` 单例容器），改服务器地址靠 `rebuildApi()` 重建 Retrofit。
- `docs/`：`API.md`（REST 全量文档）、`MCP.md`（MCP 工具参数与客户端配置）、两份竞品对比（含路线图）。
- `docs/prototype/web/`：Web 端 UI 原型（纯静态零依赖，双击 `index.html` 预览，内置模拟数据）；结构/样式/交互与 `static/` 一一对应，见 `docs/prototype/README.md`。

## 关键设计约定（改动前必读）

- **客户端生成 UUID 主键**：离线创建带本地 id，联网按 id upsert；不要引入服务端自增 id。
- **软删除 + updatedAt 水位线**：所有实体继承 `entity/BaseEntity`（含 id/deleted/审计字段），删除一律软删除、经同步传播；增量拉取以响应里的 `serverTime` 为水位线，不要用客户端时间。任务「彻底清除」仅追加 `purged` 标记（记录保留），不要引入 repository 物理删除。
- **审计字段自动填充**：`createdAt/updatedAt/createdBy/updatedBy` 由 JPA Auditing（`config/JpaAuditConfig`）填充，创建人/修改人取当前用户 ID、系统写库默认 `SYSTEM`；字段仅落库，不要加进 DTO 或同步协议。
- **LWW 冲突解决**：push 时服务端版本较新则拒绝该条并返回 `conflicts`，客户端随后拉服务端版本覆盖本地。改 `SyncService`/`SyncController` 前先读 `docs/API.md` 的 sync 一节。
- **重复任务仅在服务端完成时生成下一次**，避免多端重复生成——客户端不要本地预生成。
- **PUT 为全量覆盖语义**；Jackson 配置 `default-property-inclusion: non_null`。
- **安全**：无状态 JWT（HS256）+ BCrypt；`SecurityConfig` 中放行 `/api/auth/**`、`/h2-console/**`、静态 GET；其余全部鉴权且按用户隔离数据，新接口默认即受保护，不要绕过 `CurrentUserService` 取当前用户。
- **日期解析**：统一走 `util/DateUtil`（宽松解析多种格式）；快速添加语法解析在 `util/SmartParseUtil`。日期相关测试必须固定日期（参考 `SmartParseUtilTest` 的 `TODAY` 常量，此前因时间依赖出过 flaky）。

## 已知坑

- **Android `data/` 包缺失**：`ServiceLocator.kt`、`MainViewModel.kt`、`SyncWorker.kt` 引用 `com.cloudtodo.android.data.local.db / data.remote / data.repository / data.prefs`，但这些文件既不在磁盘也不在 git —— Android 当前无法编译。根因见下一条。
- **根 `.gitignore` 的 `data/` 规则会误伤源码**：它没有前导斜杠，匹配任意层级名为 `data` 的目录，包括 Android 源码包 `android/app/src/main/java/com/cloudtodo/android/data/`（`git check-ignore` 可验证）。任何放进 `data/` 目录的文件都不会被提交，需改成 `/data/` 修复。
- **H2 模式的数据库路径是相对 CWD 的**（`./data/cloudtodo-db`，仅 `SPRING_PROFILES_ACTIVE=h2` 时使用）：本工作区的运行数据在仓库根 `data/`（已 gitignore，含 H2 文件库和 `uploads/` 附件）；从 `backend/` 目录直接启动会另建一份库。勿提交任何 `*.db` / `data/` 产物。
- **MCP 文档端口与本地默认不一致**：`docs/MCP.md` 示例用 8087（部署环境覆盖值），仓库 `application.yml` 默认是 8080；以 `application.yml` / 实际环境为准。
- **README 目录树与实际有出入**（如 Android `data/` 各子包描述），以磁盘与 git 实际文件为准。

## 敏感区域改动前先读

- Web 端页面改动（结构/样式/交互）→ **先改 `docs/prototype/web/` 原型 → 用户确认 → 再同步实现到 `backend/.../static/`**，两边保持一致
- REST 接口增改 → `docs/API.md`（保持文档与实现同步）
- MCP 工具增改 → `docs/MCP.md`
- 同步/冲突/软删除 → `docs/API.md` sync 一节 + `SyncService`/`SyncFlowTest`
- 整体功能矩阵与设计说明 → `README.md`
