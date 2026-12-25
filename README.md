# CloudTodo — 微软 To Do 风格的跨平台待办应用

CloudTodo 是一个复刻微软 Microsoft To Do 核心功能的待办应用，包含：

- **Web 端**：Spring Boot 托管的单页应用，前端源码位于 `web/`（React 18 + TypeScript + Vite + Tailwind CSS + shadcn/ui），构建产物输出到 `backend/src/main/resources/static/`
- **Android 端**：Kotlin + Jetpack Compose（离线优先，Room 缓存 + 增量同步）
- **后端**：Spring Boot 3.3 + JPA + MySQL（可选 H2 零依赖模式）+ JWT 账号体系
- **附件存储**：可切换 **本地磁盘** / **MinIO 对象存储（S3 兼容）**
- **多端同步**：基于 updatedAt 水位线的增量拉取 + 最后写入优先（LWW）的批量推送

## 功能清单（核心待办 + 滴答清单免费版对标）

| 功能 | Web | Android | 后端 |
|---|---|---|---|
| 注册 / 登录（JWT，BCrypt 加密） | ✅ | ✅ | ✅ |
| 未登录应用介绍主页（Landing） | ✅ | — | — |
| 智能列表：我的一天 / 重要 / 已计划 / 所有 / 已完成 / 回收站 | ✅ | ✅ | ✅ |
| 我的一天“建议”区（重要或今天截止，一键加入） | ✅ | ✅ | ✅ |
| 自定义清单（增删改、分组文件夹、颜色、Emoji 图标） | ✅ | ✅ | ✅ |
| 标签（跨清单、多标签、侧边栏按标签筛选） | ✅ | ✅ | ✅ |
| 任务：标题、备注、截止日期、任务时间（起止，可全天）、提醒时间 | ✅ | ✅ | ✅ |
| 优先级（无 / 低 / 中 / 高，兼容重要星标） | ✅ | ✅ | ✅ |
| 日历视图（月 / 周 / 日 / 议程，Web 拖拽改期，Android 长按改期） | ✅ | ✅ | ✅ |
| 自适应布局（折叠屏铰链感知 / 常驻导航栏 / 标准 list-detail） | — | ✅ | — |
| 重要（星标，映射高优先级） | ✅ | ✅ | ✅ |
| 加入/移出“我的一天” | ✅ | ✅ | ✅ |
| 步骤子清单（增删改、排序、完成进度） | ✅ | ✅ | ✅ |
| 重复任务（每天 / 工作日 / 每周几 / 每月几 / 每年 + 结束日期或次数，完成后服务端生成下一次） | ✅ | ✅ | ✅ |
| 附件上传 / 下载 / 删除 | ✅ | ✅ | ✅ |
| 快速添加智能语法（解析预览 chip 可取消，支持日期/时间/标签/清单/星标/重复） | ✅ | ✅ | ✅ |
| 移动端手势（滑动完成 / 删除 + 撤销、下拉刷新同步、底部快速输入栏） | — | ✅ | — |
| 搜索（标题 + 备注）与清单 / 标签 / 优先级 / 日期 / 完成状态筛选 | ✅ | ✅ | ✅ |
| 批量操作（完成 / 重开 / 移动 / 删除 / 标签 / 优先级） | ✅ | ✅ | ✅ |
| 排序选项（智能/截止/重要性/名称/创建/手动） | ✅ | ✅ | ✅ |
| 回收站（恢复 / 彻底删除 / 清空，purged 不复活） | ✅ | ✅ | ✅ |
| 深色模式（浅色 / 深色 / 跟随系统）与基础字号 | ✅ | ✅ | — |
| 设置（外观 / 提醒 / 账号与服务器 / 同步 / 关于） | ✅ | ✅ | — |
| Web 端任务提醒（浏览器通知） | ✅ | — | — |
| 任务提醒通知（本地闹钟 + 状态复查） | — | ✅ | — |
| 番茄钟专注（专注/短休息/长休息、关联任务、白噪音、前台计时） | ✅ | ✅ | ✅ |
| 专注记录与近 7 天统计（完成次数、专注分钟、历史记录） | ✅ | ✅ | ✅ |
| 每日习惯打卡（连续天数、本月完成天数、月历、归档/恢复） | ✅ | ✅ | ✅ |
| 拖拽排序（Web）/ 手动排序（Android） | ✅ | ✅ | ✅ |
| 多端增量同步 + 冲突解决 + 离线 dirty 队列 | ✅ | ✅ | ✅ |
| 本地存储 / MinIO 对象存储切换 | ✅ | ✅ | ✅ |

## 目录结构

```
CloudTodo/
├── backend/                        # Spring Boot 后端 + Web 端静态资源
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/cloudtodo/
│       │   ├── config/             # Security / JWT / 存储装配
│       │   ├── controller/         # REST 控制器
│       │   ├── dto/                # 请求/响应 DTO
│       │   ├── entity/             # JPA 实体
│       │   ├── exception/          # 全局异常处理
│       │   ├── repository/         # Spring Data JPA
│       │   ├── service/            # 业务逻辑
│       │   ├── storage/            # StorageService 抽象 + 本地/MinIO 实现
│       │   └── util/
│       ├── main/resources/
│       │   ├── application.yml     # 默认配置（默认激活 MySQL + 本地存储）
│       │   ├── application-mysql.yml
│       │   ├── application-h2.yml  # 零依赖本地模式（SPRING_PROFILES_ACTIVE=h2）
│       │   └── static/             # Web 端构建产物（index.html + assets/*，由 web/ 工程 npm run build 生成）
│       └── test/java/com/cloudtodo/  # 单元/集成测试
├── web/                            # Web 端前端工程（React 18 + TypeScript + Vite + Tailwind + shadcn/ui）
│   ├── package.json / vite.config.ts / tailwind.config.ts / components.json
│   └── src/
│       ├── components/             # ui（shadcn 基础组件）/ layout / landing / auth / tasks / calendar / focus / habits / modals / common
│       ├── lib/                    # api.ts（HTTP 客户端）/ auth-crypto.ts（登录信封加密）/ quick-parse.ts / notifications.ts / utils.ts
│       ├── store/                  # Zustand 全局仓库（数据 + 同步 + 偏好 + 番茄钟）
│       └── types/api.ts            # 后端 DTO 类型定义
├── android/                        # Android 端（Kotlin + Compose）
│   ├── settings.gradle.kts / build.gradle.kts / gradle.properties
│   └── app/src/main/java/com/cloudtodo/android/
│       ├── data/remote/            # Retrofit API + DTO
│       ├── data/local/             # Room 数据库
│       ├── data/repository/        # 离线优先仓库 + 同步
│       ├── data/prefs/             # DataStore 设置
│       ├── domain/model/           # 视图模型
│       ├── reminder/               # 任务提醒（AlarmManager + 通知）
│       ├── sync/                   # WorkManager 同步
│       └── ui/                     # Compose 界面
│           ├── screens/            # 登录 / 主界面 / 任务详情 / 日历视图
│           └── adaptive/           # 自适应布局（折叠屏双栏 + 铰链感知 + 常驻导航栏）
├── admin-web/                      # 管理后台 SPA（Vue3 + Vite + Element Plus，独立部署）
└── docs/
    ├── API.md                     # API 文档（含会员/订单/管理后台接口）
    ├── ADMIN-WEB.md               # 管理后台构建、部署与安全说明
    ├── 竞品对比-Microsoft-ToDo.md  # 与微软 To Do 差异分析（含路线图）
    └── 竞品对比-滴答清单.md        # 与滴答清单差异分析（含路线图）
```

## 商业化与部署模式

后端内置两种部署模式，由 `CLOUDTODO_DEPLOY_MODE` 控制，**默认 `self-hosted`**：

| 模式 | 适用场景 | MCP / API Key | 附件配额 | 管理后台菜单 |
|---|---|---|---|---|
| `self-hosted`（默认） | 开源自部署 | 实例存在有效 License 即解锁 | 不限（用自建磁盘/MinIO） | 概览 / 用户 / License |
| `saas` | 官方云运营 | 用户购买 Pro 永久买断版 | 免费 100MB + 云扩容套餐 | 概览 / 用户 / 订单 / 商品与兑换码 / License |

- 商品与初始 SKU 由 `V3__commercial_and_admin.sql` 内置（`LIFETIME_PRO` 永久买断、`CLOUD_1Y_5G` 云扩容）。
- 存量库升级时 `EntitlementBackfillRunner` 会自动为老用户补齐免费权益记录（幂等）。
- 在线支付默认关闭，配置 `VIBEPAY_*` 并置 `VIBEPAY_ENABLED=true` 后启用（`alipay.trade.page.pay` 收单 + `alipay.trade.refund` 原路退款）。

```bash
# 管理后台必配：独立于 C 端的 JWT 密钥（≥32 字节，缺失或使用示例值会直接启动失败）
export CLOUDTODO_ADMIN_JWT_SECRET='请替换为随机 32+ 字节'
# 首个超管（admin_users 为空时初始化；密码留空则随机生成，非 dev 环境写入 ./data/admin-init-password.txt）
export ADMIN_INIT_USERNAME=admin
export ADMIN_INIT_PASSWORD='请设置强密码'
```

## 快速开始

### 1. 启动后端（默认 MySQL）

前置条件：本地 MySQL 服务已运行（默认连接 `root/root@127.0.0.1:3306`，首次启动自动建库 `cloudtodo`；无 MySQL 环境可跳到第 2 节用 H2 零依赖模式）。

```bash
cd backend
mvn spring-boot:run
# 或打包后运行
mvn package
java -jar target/cloudtodo-backend-1.0.0.jar
```

- Web 端入口：<http://localhost:8080>
- 默认数据库为 MySQL（127.0.0.1:3306/cloudtodo，首次启动自动建库），连接参数可用环境变量覆盖：`MYSQL_HOST / MYSQL_PORT / MYSQL_DB / MYSQL_USER / MYSQL_PASSWORD`
- 附件默认持久化在 `./data/uploads`（与数据库无关，可用 `STORAGE_LOCAL_ROOT` 覆盖）

### 2. 切换 H2（零依赖本地模式）

```bash
SPRING_PROFILES_ACTIVE=h2 mvn spring-boot:run
# H2 控制台：<http://localhost:8080/h2-console>，文件库在 ./data/cloudtodo-db
```

### 3. 切换 MinIO 对象存储

```bash
# 启动 MinIO（任意 S3 兼容服务）
minio server /data/minio --console-address :9001

# 以对象存储模式启动 CloudTodo
STORAGE_TYPE=minio \
MINIO_ENDPOINT=http://127.0.0.1:9000 \
MINIO_ACCESS_KEY=minioadmin \
MINIO_SECRET_KEY=minioadmin \
MINIO_BUCKET=cloudtodo \
java -jar target/cloudtodo-backend-1.0.0.jar
```

bucket 不存在时会自动创建；附件下载返回 7 天有效的预签名 URL。
当前生效的存储模式可通过 `GET /api/system/storage-info` 或 Web 端左下角徽标查看。

### 3.5 Web 前端开发与构建（`web/`）

Web 端为独立前端工程（React 18 + TypeScript + Vite + Tailwind CSS + shadcn/ui），采用「方案 A」托管：
开发期由 Vite 代理 `/api` 到 Spring Boot，生产构建直接写回 `backend/src/main/resources/static/`，保持单 Jar 一键启动。

```bash
cd web
npm install
npm run dev                  # 本地开发（默认代理 /api -> http://127.0.0.1:8080，可用 VITE_API_PROXY_TARGET 覆盖）
npx tsc --noEmit             # TypeScript 类型检查
npm test                     # 前端单测（信封加密 / 智能语法解析，Vitest）
npm run build                # 构建并输出到 ../backend/src/main/resources/static（清空旧产物）
npm run build:standalone     # 输出到 web/dist（供 Nginx 独立托管，/api 反代到后端）
```

- 构建产物为 `static/index.html` + `static/assets/*`（哈希 JS/CSS）+ `manifest.webmanifest` / `vite.svg`；Spring Security 已对 `GET /`、`/index.html`、`/assets/**`、`/vite.svg`、`/manifest.webmanifest` 匿名放行。
- 路由采用单页视图状态驱动（无 History 子路径），不会与 `/api/**`、`/mcp/**`、`/h2-console/**`、`/swagger-ui/**` 冲突。
- 设置项沿用既有 `localStorage` 键名（`ct_token`、`ct_last_sync`、`ct_theme`、`ct_font_size`、`ct_sort`、`ct_auto_sync`、`ct_notify_sound`、`ct_notify_summary`）与专注/习惯本地键，刷新后偏好保持。
- 登录/注册自动兼容 `/api/auth/crypto-key` 公钥信封加密（AES-256-GCM + RSA-OAEP-256、AAD 固定字段顺序、公钥指纹 TOFU 缓存）；后端未启用（404）时自动回落明文。
- 修改 Web 界面后请重新执行 `npm run build`，将产物一并提交（`.gitignore` 仅忽略 `web/node_modules/` 与 `web/dist/`）。

### 4. 构建 Android 端

```bash
cd android
./gradlew assembleDebug        # 产出 app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # JVM 单元测试
```

- 登录页默认连**官方云端** `https://todo.codesue.dev`，只填邮箱和密码即可；
  要用自己的服务器，点登录页底部的「设置自建服务器」填写地址（留空即回到官方云端）。
- 同步策略：本地修改先写 Room → WorkManager 触发 push（LWW）→ pull 增量变更；每 15 分钟周期同步。
- 任务提醒：本地 AlarmManager 到点通知，无需服务端推送。

### 5. Android 端自适应布局（折叠屏 / 平板）

界面按**窗口宽度**自动切换形态，折叠屏展开、平板横屏能充分利用大屏：

| 窗口宽度 | 形态 | 导航 | 右栏 |
|---|---|---|---|
| < 600dp（Compact） | 单栏，列表 / 详情整屏切换 | 模态抽屉 | 整屏 |
| 600–840dp（Medium） | `列表 \| 右栏` 双栏 | 模态抽屉 | 右栏常驻 |
| ≥ 840dp（Expanded） | `导航栏 \| 列表 \| 右栏` 三栏 | 常驻导航栏 | 右栏常驻 |

- 折叠屏参考：Pixel Fold 内屏 ≈841dp、Z Fold 内屏 ≈904dp → 展开落 Expanded；折叠态 ≈400dp → Compact（行为与手机完全一致）。
- **铰链感知**：用 `androidx.window` 读取 `FoldingFeature`，存在分隔型折痕时两个面板分别落在折痕两侧（竖向折痕 → 左右分栏，横向折痕 → 上下分栏），内容不会被物理折痕切断。
- 任务列表在宽屏下按可用宽度自动分列（窄屏 1 列，宽屏 2–3 列）；详情内容最大宽度 640dp，避免文字被拉伸。
- **右栏两态**：选中任务 → 任务详情（三栏：菜单 | 任务 | 详情）；未选中 → 「我的一天」面板（今日进度 + 今日任务 + 建议 + 已完成分组），见 `ui/adaptive/MyDayPane.kt`；再次点击已选中项或详情顶栏「收起」可取消选中。
- 决策逻辑为纯函数（`ui/adaptive/AdaptiveLayoutPolicy.kt`），有 JVM 单元测试覆盖。

### 6. Android 端移动端交互

- **滑动手势**（`SwipeToDismissBox`）：任务行右滑完成（回收站内为恢复）、左滑删除（回收站内为彻底删除）；删除后 Snackbar「撤销」可恢复。
- **下拉刷新同步**（`PullToRefreshBox`）：列表顶部下拉触发同步，与顶栏同步按钮共用同一状态。
- **底部快速输入栏**：列表底部常驻输入行，回车即建（智能语法）；「我的一天」视图下自动加入我的一天；FAB 收敛为「完整选项」入口（清单 / 标签 / 日期 / 提醒）。
- 触控与反馈：勾选触点 44dp、完成切换带触觉反馈、选中态与勾选态过渡动画。

## MCP 接入（AI Agent）

后端内置 MCP（Model Context Protocol）服务端，AI Agent 可接入并**读取/创建任务、清单、分组，查看任务详情；管理每日习惯与打卡；查询专注记录与专注统计**：

- 端点：`POST http://localhost:8087/mcp`（Streamable HTTP，JSON-RPC 2.0）
- 鉴权：`Authorization: Bearer <API Key>`（Web 端侧边栏「🔑 API Key 管理」生成，长期有效、可吊销、仅限 MCP；也支持登录 JWT）
- 14 个工具：任务类 `list_folders` / `create_folder` / `list_lists` / `create_list` / `list_tasks` / `get_task` / `create_task`；习惯专注类 `list_habits` / `list_habit_checkins` / `create_habit` / `checkin_habit` / `update_habit` / `list_focus_sessions` / `focus_summary`

```bash
# Claude Code 接入示例
claude mcp add --transport http cloudtodo http://localhost:8087/mcp \
  --header "Authorization: Bearer ctk_xxx"
```

完整工具参数、协议行为与客户端配置见 [docs/MCP.md](docs/MCP.md)。

## 测试

```bash
# 后端：158 个测试（单元 + MockMvc 集成）
cd backend && mvn test

# Android：58 个 JVM 单元测试（日期/重复规则/DTO 映射/同步策略/布局等）
cd android && ./gradlew testDebugUnitTest
```

## 设计说明

- **双 ID**：内部 `id` 为 BIGINT 雪花主键，`external_id` 为唯一 UUID；客户端仍生成 UUID，REST/sync 协议不变，数据库关联使用内部 BIGINT。
- **物理规范列**：`del/status/create_by/create_by_name/create_time/update_by/update_by_name/update_time/tenant_id`；软删除映射 `del`。Flyway 管理 H2/MySQL 新库，运行 `ddl-auto: validate`，测试 `create-drop`；多实例须配置不同 `SNOWFLAKE_MACHINE_ID`（0-1023）。
- **软删除 + updatedAt 水位线**：所有表带 `deleted` 标记，删除只打标记、同步时传播到其他设备；增量拉取以服务端返回的 `serverTime` 为水位线。任务「彻底清除」仅追加 purged 标记（记录保留、不可恢复）。
- **审计字段**：所有表由服务端自动填充 `createdBy/createdAt/updatedBy/updatedAt`（JPA Auditing），创建人/修改人取当前登录用户 ID，系统写库默认 `SYSTEM`；字段仅落库、不在响应中返回。
- **LWW 冲突处理**：push 时服务端版本更新则拒绝该条并返回 conflicts，客户端随后拉取服务端版本覆盖本地。
- **重复任务**：仅在服务端完成时生成下一次任务，避免多端重复生成。
- **安全**：JWT（HS256，默认 30 天）+ BCrypt；另有 MCP 专用 API Key（仅存哈希、可吊销）；接口按用户隔离数据。
- **认证请求加密**：`app.auth-crypto.enabled=true` 后，登录/注册仅接受 RSA-OAEP-SHA256 + AES-256-GCM 信封，绑定 `keyId/requestId/timestamp/path`，单机内存防重放 120 秒，登录带 IP+邮箱限流与失败递增延迟；默认关闭以兼容既有明文客户端。客户端通过 `/api/auth/crypto-key` 获取公钥和 SHA-256 指纹并采用 TOFU 缓存，首次信任须核对可信渠道指纹。完整协议和配置见 [docs/API.md](docs/API.md#认证请求加密可选)。
