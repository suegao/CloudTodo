# CloudTodo 工作区说明（给 AI Agent）

微软 To Do 风格跨平台待办应用，单仓库三部分：Spring Boot 后端（内托管 Web SPA）、Android 端、文档。注释/文档/UI 文案均为中文，新增内容保持一致。

## 常用命令

```bash
# 后端（Java 17 + Maven，默认 MySQL（127.0.0.1:3306/cloudtodo），端口 8080）
cd backend && mvn spring-boot:run     # 启动（连接参数用 MYSQL_* 环境变量覆盖）
cd backend && mvn test                # 全量测试（单元 + MockMvc 集成，测试固定用 H2 内存库）
cd backend && mvn package             # 打包 target/cloudtodo-backend-1.0.0.jar
SPRING_PROFILES_ACTIVE=h2 mvn spring-boot:run   # 切回 H2 零依赖模式（文件库 ./data/cloudtodo-db）

# 管理后台（Vue3 + Vite + Element Plus，默认 5174，/api 代理到后端 12313）
cd admin-web && npm run dev          # 本地开发
cd admin-web && npm run build        # 产出 dist/（纯静态，Nginx 托管 + 反代 /api）

# Android（Kotlin + Compose，Gradle 8.8，minSdk 26 / target 35）
cd android && ./gradlew assembleDebug       # 产出 app/build/outputs/apk/debug/
cd android && ./gradlew testDebugUnitTest   # JVM 单元测试（CloudTodoUnitTest + AdaptiveLayoutPolicyTest）

# Web 端无构建步骤：直接改 backend/src/main/resources/static/（原生 JS，无框架/依赖）
```

## 目录与架构边界

- `backend/src/main/java/com/cloudtodo/`：controller → service → repository 分层；entity 为 JPA 实体，dto 为出入参；全局用 Lombok（`@RequiredArgsConstructor` 构造注入），不要写手写构造器/getter。
- `backend/.../commercial/`：商业化域（商品 SKU、订单状态机、用户权益、License、兑换码、`payment/` 支付通道抽象 + VibePay 实现）。
- `backend/.../admin/`：管理后台域（`security/` 独立 JWT + 方法级权限、`controller/`、`service/`），与 C 端鉴权彻底隔离。
- `backend/.../audit/`：后台敏感操作审计（`admin_audit_logs`，退款/补单/调权/封禁/吊销等必须留痕）。
- `admin-web/`：管理后台 SPA（Vue3 + Vite + Element Plus），独立部署，见 `docs/ADMIN-WEB.md`。
- `backend/.../storage/`：`StorageService` 抽象 + 本地/MinIO 双实现，由 `STORAGE_TYPE` 环境变量切换；改附件逻辑必须同时兼顾两种实现。
- `backend/.../mcp/`：内置 MCP 服务端（Streamable HTTP，`POST /mcp`，JSON-RPC 2.0，复用 Web 端 JWT）；7 个工具在 `McpToolHandlers`，新增工具须同步更新 `docs/MCP.md`。
- `backend/.../static/`：Web SPA，全部逻辑集中在单文件 `js/app.js`（约 1300 行）。
- `android/app/src/main/java/com/cloudtodo/android/`：手工 DI（`ServiceLocator` 单例容器），改服务器地址靠 `rebuildApi()` 重建 Retrofit。
- `android/.../ui/adaptive/`：折叠屏 / 平板宽屏自适应布局。`AdaptiveLayoutPolicy` 是**纯函数**决策层（宽度类 + 铰链 → 布局形态，有 JVM 单测）；`FoldState` 把 `androidx.window` 的 `FoldingFeature` 收敛成纯数据类；`AdaptiveHome` 是宽屏根布局（rail + 列表 pane + 详情 pane）；`AdaptiveNavigationRail` 是常驻导航栏。
- `android/.../ui/screens/`：紧凑屏入口（`MainScreen` / `TaskDetailScreen`）。宽屏复用其中的 `TaskListPane` / `TaskDetailPane`——**改这两个界面前先确认紧凑屏路径不受影响**。
- `docs/`：`API.md`（REST 全量文档）、`MCP.md`（MCP 工具参数与客户端配置）、`ANDROID-FOREGROUND-SERVICE.md`（前台服务类型与 Google Play 申报）、两份竞品对比（含路线图）。
- `docs/prototype/web/`：Web 端 UI 原型（纯静态零依赖，双击 `index.html` 预览，内置模拟数据）；结构/样式/交互与 `static/` 一一对应，见 `docs/prototype/README.md`。
- `docs/prototype/android/`：Android 端 UI 原型（含「📱 折叠屏」宽屏形态）。

## 关键设计约定（改动前必读）

- **客户端生成 UUID 主键**：离线创建带本地 id，联网按 id upsert；不要引入服务端自增 id。
- **软删除 + updatedAt 水位线**：所有实体继承 `entity/BaseEntity`（含 id/deleted/审计字段），删除一律软删除、经同步传播；增量拉取以响应里的 `serverTime` 为水位线，不要用客户端时间。任务「彻底清除」仅追加 `purged` 标记（记录保留），不要引入 repository 物理删除。
- **审计字段自动填充**：`createdAt/updatedAt/createdBy/updatedBy` 由 JPA Auditing（`config/JpaAuditConfig`）填充，创建人/修改人取当前用户 ID、系统写库默认 `SYSTEM`；字段仅落库，不要加进 DTO 或同步协议。
- **LWW 冲突解决**：push 时服务端版本较新则拒绝该条并返回 `conflicts`，客户端随后拉服务端版本覆盖本地。改 `SyncService`/`SyncController` 前先读 `docs/API.md` 的 sync 一节。
- **重复任务仅在服务端完成时生成下一次**，避免多端重复生成——客户端不要本地预生成。
- **PUT 为全量覆盖语义**；Jackson 配置 `default-property-inclusion: non_null`。
- **安全**：无状态 JWT（HS256）+ BCrypt；`SecurityConfig` 中放行 `/api/auth/**`、`/h2-console/**`、静态 GET；其余全部鉴权且按用户隔离数据，新接口默认即受保护，不要绕过 `CurrentUserService` 取当前用户。
- **日期解析**：统一走 `util/DateUtil`（宽松解析多种格式）；快速添加语法解析在 `util/SmartParseUtil`。日期相关测试必须固定日期（参考 `SmartParseUtilTest` 的 `TODAY` 常量，此前因时间依赖出过 flaky）。
- **商业化部署模式**：`CLOUDTODO_DEPLOY_MODE` 默认 `self-hosted`（开源自部署不限配额、License 解锁 MCP）；`saas` 才启用免费 100MB 配额 + Pro 买断门禁。改默认值前先想清楚对自部署用户的影响。
- **管理后台鉴权**：独立密钥 `CLOUDTODO_ADMIN_JWT_SECRET`（≥32 字节，缺失/过短/示例值直接启动失败），令牌 `scope=admin`，C 端令牌与管理令牌互不通用；登录后下发 HttpOnly + SameSite=Strict Cookie，前端不存 token。
- **后台角色边界**：`SUPER_ADMIN` 可动钱与发权；`OPS` 只读 + 启停用户/解绑 License/作废兑换码。新增后台写接口必须用 `@PreAuthorize(AdminPermissions.SUPER_ADMIN_ONLY)` 显式收口。
- **退款语义**：`refundOrder(id, remark, offline)`；默认走渠道原路退款（`alipay.trade.refund`），渠道成功后才置 `REFUNDED` 并回收权益；已线下退款必须传 `offline=true`，不要出现「只改库、钱没退」。

## 已知坑

- **Android `androidx.window` 需联网下载**：`androidx.window:window:1.3.0`（折叠铰链感知）不在本地 Gradle 缓存里，首次构建要能访问 `dl.google.com`；`material3-window-size-class` 由 compose-bom 带入。离线环境可删掉该依赖并把 `FoldState` 降级为 null（布局退化为纯宽度分栏）。
- **Android 布局有两套路径**：`MainActivity.CloudTodoApp` 按窗口宽度类分流 —— Compact 走 `NavHost`（`main` / `detail/{taskId}`，整屏切换），Medium/Expanded 走 `AdaptiveHome`（双栏）。两条路径共用 `TaskListPane` / `TaskDetailPane`，但**只有紧凑屏路径有返回栈**；改导航时两条都要看。
- **宽屏下 `TaskDetailPane` 的 `task == null` 不返回**，而是渲染空状态；紧凑屏的 `TaskDetailScreen` 仍走 `onBack()` 返回。这是有意区分，不要合并。
- **本机没有模拟器 / KVM**，Android 视觉验收只能靠编译 + JVM 单测 + 原型预览，真机效果需用户侧确认。
- **Android 前台服务类型牵涉 Google Play 审核**：番茄钟/白噪音服务声明为 `specialUse`（清单 4 处声明缺一不可），上架 Play 需在控制台申报 `Foreground service types`，sideload/内部分发不受影响；规则、申报文案与替代方案见 `docs/ANDROID-FOREGROUND-SERVICE.md`。
- **H2 模式的数据库路径是相对 CWD 的**（`./data/cloudtodo-db`，仅 `SPRING_PROFILES_ACTIVE=h2` 时使用）：本工作区的运行数据在仓库根 `data/`（已 gitignore，含 H2 文件库和 `uploads/` 附件）；从 `backend/` 目录直接启动会另建一份库。勿提交任何 `*.db` / `data/` 产物。
- **MCP 文档端口与本地默认不一致**：`docs/MCP.md` 示例用 8087（部署环境覆盖值），仓库 `application.yml` 默认是 8080；以 `application.yml` / 实际环境为准。
- **管理后台未配置 `CLOUDTODO_ADMIN_JWT_SECRET` 会启动失败**：这是故意的 fail-fast，不要为了「能起来」把默认值写回 `application.yml`。随机初始超管密码非 dev 环境写入 `./data/admin-init-password.txt`，首次登录后删除。
- **存量库升级会执行权益回填**：`EntitlementBackfillRunner` 启动时按批为老用户补 `user_entitlements`（幂等）。若老用户查询权益仍 404，先看该 Runner 日志。
- **`orders.create_time` 由 JPA Auditing 强制写入**：构造「历史订单」类测试需用 SQL 回拨时间，`Order.builder().createTime(...)` 会被 `@CreatedDate` 覆盖。
- **README 目录树与实际有出入**（如 Android `data/` 各子包描述），以磁盘与 git 实际文件为准。

## 敏感区域改动前先读

- Web 端页面改动（结构/样式/交互）→ **先改 `docs/prototype/web/` 原型 → 用户确认 → 再同步实现到 `backend/.../static/`**，两边保持一致
- Android 界面改动（结构/样式/交互）→ **先改 `docs/prototype/android/` 原型 → 用户确认 → 再同步实现到 Compose 代码**
- Android 断点 / 分栏规则改动 → `ui/adaptive/AdaptiveLayoutPolicy.kt`（纯函数，改动必须同步 `AdaptiveLayoutPolicyTest.kt`）
- REST 接口增改 → `docs/API.md`（保持文档与实现同步）
- MCP 工具增改 → `docs/MCP.md`
- 同步/冲突/软删除 → `docs/API.md` sync 一节 + `SyncService`/`SyncFlowTest`
- 整体功能矩阵与设计说明 → `README.md`
