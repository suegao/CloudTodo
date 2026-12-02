# UI 原型

CloudTodo 的页面原型：纯静态、零依赖，**双击对应 `index.html` 即可打开**（或用 VSCode Live Preview / 任意静态服务器托管），无需启动后端。

- `web/`：Web 端原型（与 `backend/src/main/resources/static/` 对应）
- `android/`：Android 端原型（模拟 Kotlin + Compose Material 3 界面，与 `android/.../ui/screens/` 对应）

## 修改流程（约定，两端一致）

1. 任何页面改动（结构 / 样式 / 交互），**先改本原型**；
2. 让用户打开原型确认效果；
3. 确认后再把改动同步实现到真实代码（Web → `backend/src/main/resources/static/`，Android → Compose 代码），保持两边一致。

---

# Web 端原型（`web/`）

## 与真实代码的对应关系

| 原型文件 | 对应真实实现 | 说明 |
| --- | --- | --- |
| `web/index.html` | `backend/src/main/resources/static/index.html` | DOM 结构 1:1，元素 id 一致；仅多出左下角「原型」工具栏与 4 个 `proto-*` id |
| `web/css/styles.css` | `static/css/styles.css` | 原样拷贝；样式改动先在这里改 |
| `web/css/proto.css` | 无对应 | 仅原型工具栏样式，不属于真实 UI |
| `web/js/app.js` | `static/js/app.js` | 交互行为 1:1 的纯前端模拟版，无网络请求 |
| `web/js/emoji-data.js` | `static/js/emoji-data.js` | 原样拷贝 |

## 设计系统（2026-11-22 改版，已同步真实代码）

改版目标：**简约扁平**（单一画布 + 发丝分割线代替卡片边框阴影）+ 配色柔和克制 + 功能位置对齐主流待办应用。

### 1. 设计令牌（`css/styles.css` 顶部 `:root`）

所有颜色 / 间距 / 字号 / 圆角 / 阴影都有令牌，禁止再写裸 px 数值。

| 组 | 令牌 |
| --- | --- |
| 品牌主色 | `--primary` `#3b6fd4`（原 `#2564cf` 降饱和）、`--primary-hover`、`--primary-active`、`--primary-subtle`、`--primary-tint` |
| 表面 | `--bg` `#f7f8fa`（应用底）、`--surface` `#ffffff`（画布）、`--surface-2` `#f1f3f6`（二级面） |
| 线条 | `--border` `#e7e9ee`（发丝线）、`--border-strong` `#d3d7de` |
| 文本 | `--text` `--text-2` `--text-3` |
| 语义 | `--danger` / `--danger-subtle`、`--success` / `--success-subtle`、`--star`、`--overlay`、`--toast-bg`、`--select-chevron`（主题各一份） |
| 间距 | `--sp-1`…`--sp-10`（4/8/12/16/20/24/32/40） |
| 字号 | `--fs-xs` 11.5 → `--fs-3xl` 30 |
| 圆角 | `--radius-xs` 6 / `-sm` 8 / `-md` 10 / `-lg` 14 / `-pill` 999 |
| 阴影 | `--shadow-sm` / `-md` / `-lg`（**只用于浮层**，列表行不用） |
| 动效 | `--transition` 160ms `cubic-bezier(.4,0,.2,1)` |

深色模式在 `html[data-theme="dark"]` 里给**全部**令牌一一对应覆盖；原实现中散落的硬编码色（`#fff`、`#fafbfc`、`#c9ced6`、`#1b2431`、深色下失效的 `select` 箭头 SVG）已全部令牌化。

### 2. SVG 线性图标

- 图标精灵内联在 `index.html` 顶部：`<svg style="position:absolute;width:0;height:0;overflow:hidden">` + 42 个 `<symbol id="i-xxx" viewBox="0 0 24 24">`。
- 引用方式：`<svg class="ic"><use href="#i-sun"></use></svg>`；`fill` / `stroke` / `stroke-width` 全部由 CSS `.ic` 继承，随 `currentColor` 自动跟随主题与激活态。
- 尺寸档位：`.ic` 16px（默认）/ `.ic-sm` 13px / `.ic-lg` 20px / `.ic-xl` 26px。
- **结构性图标全部换成 SVG**（导航、顶栏、按钮、chips、空态、弹窗、详情面板、落地页功能卡）；**清单图标仍是 Emoji**（那是用户自选数据，走 `emoji-data.js` 与后端 `list.icon`，不改）。
- 品牌标记 🍁 保留（侧边栏 / 落地页 / 登录页三处），放在圆角底色块里。

### 3. 布局与信息架构

```
┌ 侧边栏 248px ─────┬ 主区 ──────────────────────────────────────┐
│ 🍁 枫哥待办         │ 我的一天  3 个未完成·11月22日  [排序][筛选][主题]│ ← 顶栏
│ [🔍 搜索任务]       │ ────────────────────────────────────────── │
│ ☀️ 我的一天    3    │ [＋ 添加任务，支持：明天下午3点开会 #标签 @清单]│
│ ⭐ 重要        2    │ ────────────────────────────────────────── │
│ 📅 已计划           │ ○  整理季度 OKR 材料                   ★   │ ← 发丝线，无卡片
│ 📋 所有任务         │    重要 · 今天 15:00                          │
│ ─────────────      │ ────────────────────────────────────────── │
│ 🗓 日历             │ ○  下午 3 点 · 项目评审会                         │
│ ─────────────      │ 已完成 (2)                                     │
│ 清单      📁＋ ＋   │ ✓  晨跑 5 公里                                │
│  ▾ 工作 ▾ 个人 …    │                                                  │
│ ─────────────      │                                                  │
│ ⌄ 标签        ✎    │  ← 标签分区（常驻可见，清单长时清单区滚动）    │
│  # 工作        5   │                                                  │
│  # 私事        3   │                                                  │
│ ─────────────      │                                                  │
│ ✅ 已完成     5     │                                                  │
│ 🗑 回收站     2     │                                                  │
│ ─────────────      │                                                  │
│ 🟢 已同步 12:03 ⟳   │                                                  │
│ (枫) 枫哥待办   ⚙   │                                                  │
└────────────────────┴──────────────────────────────────────────────────┘
```

- 侧边栏（`--bg` 底，弱化）分组：**任务视图**（我的一天 / 重要 / 已计划 / 所有任务）→ 分隔线 → **日历** → **清单**（分组树，可滚动）→ **标签**（常驻可见）→ 底部 **已完成 / 回收站**（贴近用户行）。新增容器 `#smart-nav-bottom`、`.sidebar-scroll`。

- 主区（`--surface` 白底）为唯一画布；任务行用 `border-bottom` 发丝线分隔，**去掉卡片边框 / 圆角 / 阴影 / hover 位移**；选中态 = `--primary-tint` 底 + 左侧 3px 主色竖条。
- 顶栏（原 `.main-header`，现 `.app-bar`）：左 = 视图标题 + 计数副标题同行；右 = 排序下拉 → 筛选分段控件 → 主题图标按钮 → 清除已完成（仅「已完成」视图显示）。
- 快速添加条：`--surface-2` 底、聚焦时转白底 + 主色描边。

## 原型说明

- 内置模拟数据（任务 / 清单 / 分组 / 步骤 / 附件 / API Key），日期相对「今天」生成，**刷新页面即重置**。
- 主题默认浅色；顶栏右侧主题按钮（显示器 / 太阳 / 月亮图标）循环「跟随系统 → 浅色 → 深色」。
- 左下角「原型」工具栏可快速切换 登录页 / 主界面 / 介绍页 / 重置数据（非真实 UI）。
- 默认打开为**未登录介绍页（Landing）**：品牌位 + 主视觉标语 + 纯 CSS 绘制的产品界面示意 + 核心功能卡片（含 MCP/AI 接入）+ 页脚；点「登录 / 开始使用」进入登录/注册视图。真实代码行为一致：未登录访问 `/` 即展示介绍页。
- Web 界面展示名为「枫哥待办」（logo 🍁），代码 / 仓库名仍为 CloudTodo。
- 登录 / 注册、同步、通知、附件下载均为模拟交互，不发起任何网络请求。

## 与真实实现的已知差异

- **设计系统已同步**（2026-11-22）：令牌 / SVG 图标 / 扁平化样式 / 新侧边栏结构均已同步到 `backend/src/main/resources/static/`，两边保持一致；真实页面刷新缓存版本号为 `/css/styles.css?v=13`、`/js/app.js?v=14`（改样式后需同步递增）。
- 日历视图与任务时间（截止日期/任务时间/结束时间/提醒解耦、月/周双视图、拖选创建、拖拽改期、创建弹窗步骤）已于 2026-11-21 **同步到真实代码**（`backend/src/main/resources/static/` + 后端 `dueTime/dueEndTime` 字段与 `view=calendar` 接口），本原型仍保留同期交互供对照。
- 排序下拉菜单会高亮当前排序项（真实代码暂未同步该高亮，属原型先行的小修正）。
- 快速添加：原型内**模拟解析日期+时间**；真实环境由 `POST /api/tasks/parse-smart` 解析（时间已落 `dueTime`，不再自动设置提醒）。
- 附件「下载」仅弹提示；「上传文件」使用真实文件名/大小做本地展示。
- 真实代码中清单删除（`deleteList`）尚未接入任何 UI 按钮，原型保持一致；如需补充该功能，先在原型上确认再实现。
- **色板跨端待跟进**：Web 端主色改为 `#3b6fd4`（降饱和）后，Android 端 `ui/theme/Theme.kt` 与 `docs/prototype/android/css/android.css` 仍用旧的 `#2564cf` 色板，后续需一并同步。

---

# Android 端原型（`android/`）

> 2026-11-21 新增。模拟 Compose 界面供确认后再编码；模拟数据与 Web 原型同源（相同任务 / 清单 / 分组）。

## 与真实代码的对应关系

| 原型部分 | 对应真实实现 | 说明 |
| --- | --- | --- |
| 登录 / 注册页 | `ui/screens/LoginScreen.kt` | 服务器地址 / 邮箱 / 密码 / 昵称（注册模式）、显示密码切换 |
| 主界面（抽屉 + 任务列表） | `ui/screens/MainScreen.kt` | 智能列表 + 分组清单抽屉、搜索栏、建议区、任务卡片 chips、Extended FAB |
| 任务详情页 | `ui/screens/TaskDetailScreen.kt` | 标题 / 完成 / 我的一天 / 清单 / 截止 / 提醒 / 重复 / 备注 / 步骤 / 附件 / 删除 |
| 宽屏 / 折叠屏形态（📱 折叠屏切换） | `ui/adaptive/AdaptiveHome.kt` | 宽屏时「导航栏 \| 列表 \| 右栏」三栏，导航栏常驻；未选中任务右栏显示「我的一天」面板（2026-11-25 提案） |
| `css/android.css` | `ui/theme/Theme.kt` | 全部颜色取自该文件的浅色 / 深色两套 Material 3 色板；状态栏同真实 App（primary） |
| `js/mock-data.js` | — | 模拟数据（与 Web 原型 seed 同源，日期相对今天） |
| `css/proto.css` + 工具栏 | 无对应 | 仅原型预览用（登录页 / 主界面 / 任务详情 / 深浅色 / 折叠屏 / 重置数据） |

## 提案功能（2026-11-21 已确认并同步实现到 Compose 代码）

1. **日历视图（月 / 周）**：抽屉新增「🗓 日历」入口，对齐 Web 端已有的日历。月视图点日期新建、点任务打开详情；周视图含全天行、24 小时槽、按起止时间定位的事件块与当前时刻红线。**移动端用点击代替 Web 端的拖选创建 / 拖拽改期**（触屏拖拽在 Compose 中成本高，先按点击交互实现）。→ 已实现 `ui/screens/CalendarView.kt`。
2. **任务起止时间字段**：详情页在截止日期下方新增「任务时间 / 结束时间」两行（对应后端 `dueTime` / `dueEndTime`，Web 端已同步）；列表卡片的时间 chip 显示 `15:00–17:00`。→ 已实现（`TaskEntity`/`TaskDetailScreen`/`buildTaskChips`）。
3. **抽屉智能列表计数角标**：我的一天 / 重要 / 已完成 / 回收站显示数量（Web 端已有）。→ 已实现（`observeCounts` + `NavigationDrawerItem.badge`）。
4. **新建清单走「清单编辑」弹窗**：真实代码 `onCreateList` 误开「添加任务」对话框的 bug 已修复，与原型一致。
5. **排序菜单高亮当前项**：真实代码本就有 ✓ 高亮，无需改动。

## 提案功能（2026-11-22 新增）

6. **折叠屏 / 平板宽屏自适应**：原型工具栏新增「📱 折叠屏」切换，把手机壳切成 900×620 的展开态外壳，
   布局变为「常驻导航栏 | 任务列表 | 任务详情」三栏：点任务在**右侧栏**打开详情（不再整屏切换），
   未选中时右侧显示空状态，选中任务在左侧列表高亮。窄屏形态与之前完全一致。
   → 已实现 `ui/adaptive/`（`AdaptiveLayoutPolicy` / `FoldState` / `AdaptiveHome` / `AdaptiveNavigationRail`）。
   真实实现额外支持**铰链感知**（`androidx.window` 的 `FoldingFeature`）：竖向折痕左右分栏、横向折痕上下分栏，
   原型只用「宽 / 窄」两态模拟（折叠屏铰链位置无法在静态原型里表达）。

## 提案功能（2026-11-25 新增，已确认并实现到真实代码）

7. **标签系统（Tags）**：两端原型新增「标签」能力，交互对齐用户提供的微软 To Do 参考图。

   **设计定稿**

   | 项 | 决定 |
   |---|---|
   | 关系 | 一个任务可挂**多个**标签（多对多）；标签是**跨清单的用户级**对象 |
   | 视图 | **点击侧边栏标签筛选**：主区标题变为 `# 工作` + 计数，只显示该标签的任务（内部仍按日期分组），与参考图一致 |
   | 计数 | 侧边栏标签右侧显示**未完成**任务数（与清单计数同口径） |
   | 语法 | **`#标签名` = 标签**（可多个）；**原 `#清单名` 改为 `@清单名`**（破坏性变更）；命中已有标签则挂载，未命中则自动新建 |
   | 颜色 | v1 不做颜色，标签统一用单色 `#` 字形 |

   **Web 端原型**（`docs/prototype/web/`）
   - 侧边栏「清单」下方新增「标签」分区：折叠箭头 + 标题 + 铅笔（打开管理弹窗），条目形如 `# 工作 5`；清单区可滚动，标签区常驻可见
   - 任务详情面板新增「标签」字段：已挂标签 chips（可 × 移除）+ 「＋ 添加标签」浮层（勾选已有 / 新建）
   - 「新建任务」弹窗同样支持选标签；任务行 chip 区显示 `# 标签名`
   - 新增「管理标签」弹窗：新建 / 行内重命名 / 删除（同名标签拒绝创建）

   **Android 端原型**（`docs/prototype/android/`）
   - 抽屉新增「标签」分区（＋ 新建 / 铅笔管理），条目带未完成计数
   - 宽屏常驻导航栏在清单之后新增「标签」分组（rail 本身可滚动）
   - 任务详情页新增「标签」行（chips + 编辑 → 选择对话框）；任务卡片 chip 显示 `# 标签名`
   - 添加任务弹窗新增标签多选行；当前处于标签视图时预填该标签

   **两端一致的细节**
   - 标签视图下快速添加的任务**继承当前标签**，与语法解析出的标签**合并**（去重）
   - 删除标签是软删除：任务上的引用保留，UI 隐藏该标签
   - 新增 `.ic-hash` 样式类（`.ic-sm` 只含尺寸不含 `fill/stroke`，`#` 字形需单独声明线框样式）

   **实现状态（2026-11-25 已落地）**
   - 后端：`Tag` 实体（`tags` 表）+ `/api/tags` CRUD + `TodoTask.tagIds`（`todo_task_tags` 关联表）+ `TaskDto.tagIds` + 同步协议 `tags[]`（**tags 先于 tasks 处理**）+ `SmartParseUtil` 改 `#`/`@` 语法 + `GET /api/tasks?tagId=`
   - Web 真实代码：原型改动已同步到 `backend/src/main/resources/static/`（缓存版本 `styles.css?v=14`、`app.js?v=15`）
   - Android 真实代码：`TagEntity` + `TagDao` + `Converters`（首个 `TypeConverter`）+ `TaskEntity.tagIds` + `TaskFilter.TAG` + 抽屉标签分区 / 详情标签行 / 导航栏标签分组 / 添加任务标签多选
   - 文档：`docs/API.md`（标签端点 + 同步一节 + 语法表）、`README.md` 功能矩阵、竞品对比文档标签行已改 ✅
   - 测试：后端新增 `TagFlowTest`（11 个）+ `SyncFlowTest` 标签用例（4 个）；Android 新增标签映射与 `FilterSpec.key` 单测（5 个）

## 提案功能（2026-11-25 新增，待用户确认后编码）

> 本轮主题：**Android 界面重构**——折叠屏展开大屏利用 + 移动端组件现代化 + 设计系统对齐 Web。
> 用户已确认的设计决策：右栏默认「我的一天」面板；紧凑屏保留抽屉、强化手势触控；底部快速输入栏 + FAB 并存；原型一次确认后分两期实现。

8. **折叠屏展开：右栏「我的一天」面板**（宽屏三栏 = 导航栏 | 列表 | 右栏）：
   - 未选中任务时右栏展示「☀ 我的一天」：日期副标题、**今日进度卡**（完成 X / 共 Y + 进度条）、**待完成**任务（可勾选完成、点击打开详情）、**建议**区（重要或今天截止，一键加入）、**已完成 (N)** 分组收纳
   - 选中任务 → 右栏切换为任务详情（三栏：菜单 | 任务 | 详情）；**再次点击已选中项**或详情顶部返回 → 取消选中回到我的一天面板
   - 建议区去重：中栏正处于「我的一天」视图时（该视图自带建议卡），右栏不再重复展示
   - 对应实现：`ui/adaptive/AdaptiveHome.kt` 右栏三态 + 新增 `ui/adaptive/MyDayPane.kt`
9. **移动端组件现代化**（紧凑屏为主，宽屏中栏同样生效）：
   - **底部快速输入栏**：列表底部常驻输入行，回车 / 点发送即建（智能语法解析）；「我的一天」视图下创建自动加入我的一天（对齐 `MainViewModel.createTask`）；FAB 保留并移至输入栏上方，点击仍打开完整「添加任务」弹窗（清单 / 标签 / 日期 / 提醒）
   - **任务行滑动手势**（模拟 `SwipeToDismissBox`）：右滑 = 完成（回收站内为恢复），左滑 = 删除（回收站内为彻底删除）；滑动露出方向色块与图标，过阈值飞出执行，否则回弹；删除后 Snackbar「撤销」
   - **下拉刷新同步**（模拟 `PullToRefreshBox`）：列表顶部下拉出现指示器，过阈值触发同步
   - **已完成分组**：混合视图（如搜索含已完成）中完成态收入「已完成 (N)」分组头
10. **设计系统同步 Web 端**（`css/android.css` 色板对齐 `web/css/styles.css` 令牌）：
    - 主色 `#2564CF` → `#3b6fd4`（降饱和），`--primary-dark #2f5ebf`、`--primary-light #eaf0fc`、`--on-primary-light #244c9e`、`--primary-tint #f4f7fd`
    - 文本 / 表面 / 线条同步：`--text #1a1d23`、`--text2 #5c6472`、`--bg #f7f8fa`、`--surface2 #f1f3f6`、`--outline #e7e9ee`、`--danger #c93b3b`
    - 新增 `--success #1e8e4e` / `--success-subtle` / `--danger-subtle`（滑动手势色）与圆角令牌 `--r-sm/md/lg/xl/pill`
    - 对应实现：`ui/theme/Theme.kt` 色板 + 新增 `Type.kt` / `Shape.kt`

## 与真实实现的已知差异

- 登录后默认进入「我的一天」；智能语法添加任务原型为**本地模拟解析**，真实 App 优先调 `POST /api/tasks/parse-smart`，离线回退本地简易解析。
- 日期 / 时间选择器为 Material 组件的简化版（点选式），交互细节以 Compose `DatePicker` / `TimePicker` 实现为准。
- 同步、通知、附件下载在原型中为模拟交互；真实 App 为离线优先（Room 缓存 + dirty 队列 + LWW 同步）。
- 深浅色由工具栏切换模拟（真实 App 跟随系统）。
- 真实 App 的宽屏形态由**窗口宽度类**（Compact / Medium / Expanded）实时判定，原型只有「宽 / 窄」两个手动开关；右栏「我的一天」面板在真实实现中还覆盖 Medium 双栏（600–840dp）的未选中态。
- 标签功能两端原型与真实代码已同步：Web 侧边栏「标签」分区 / 任务详情标签行 / 管理标签弹窗；Android 抽屉标签分区 / 详情标签行 / 导航栏标签分组 / 添加任务标签多选。真实代码的标签颜色 v1 不做（与原型一致，统一单色 `#` 字形）。
- **2026-11-25 本轮重构（提案 8–10）已实现到 Compose 代码**（`feat/android-ui-refactor-prototype` 分支）：
  - 宽屏右栏「我的一天」面板 = `ui/adaptive/MyDayPane.kt` + `AdaptiveHome.kt` 右栏两态；数据流 `MainViewModel.myDayTasks` / `TodoRepository.observeMyDayAll` / 纯函数 `domain/model/MyDayStats.kt`（含 `MyDayStatsTest`）
  - 移动端组件：滑动手势 / 下拉刷新用 material3 1.3.1 的 `SwipeToDismissBox` / `PullToRefreshBox`；底部快速输入栏 + FAB 位于 `MainScreen.kt`（`QuickAddBar`）；删除撤销走 Snackbar + `MainViewModel.undoDelete`
  - 设计系统：`ui/theme/Theme.kt` 色板已同步 Web `#3b6fd4`，新增 `Type.kt` / `Shape.kt`
  - 原型中的 Pointer Events 模拟与真实 Compose 实现行为一致；原型仍保留供后续改版对照

## 2026-12-01：免费版核心体验对标滴答清单（已确认并同步实现）

- **范围**：免费版核心体验，Android + Web 同步推进；不做番茄、习惯、AI、协作、小部件等 Premium/增值模块。
- **Web 原型**：完整新建表单、可取消智能解析 chips、优先级、自定义重复、任务行 chips、已计划五段分组、完成日期分组、月/周/日/议程日历、标题+备注搜索筛选、批量操作、扩展设置、统一空态。
- **Android 原型**：同上，并增加标准 list-detail 宽屏布局、长按改期、设置页、手动主题与基础字号。
- **智能语法规则**：`明天下午3点` 与裸 `明天3点` 均解析为 `15:00`，`明天早上3点` 为 `03:00`；识别 chip 可取消并恢复原文。
- **真实实现状态**：后端任务模型/sync/批量接口、Web SPA、Android Compose 已同步落地；最终验证结果以仓库测试与联调记录为准。

## 2026-12-02：番茄钟与习惯打卡（已确认并实现）

- **范围**：Web + Android 双端云同步；专注记录与习惯/打卡进入现有 sync 协议，活动计时器仅保存在当前设备。
- **专注**：专注/短休息/长休息、25/5/15 默认时长、关联任务、本地白噪音、前台计时、提前保存/丢弃、近 7 天专注分钟与完成次数、历史记录。
- **习惯**：每日习惯新建/编辑/归档/恢复、今日打卡/取消、连续天数、本月完成天数、月历。
- **Web 原型**：`web/index.html` 新增专注/习惯视图、时长设置、结束确认、习惯编辑与白噪音开关。
- **Android 原型**：`android/index.html` 新增同等页面，并验证紧凑/宽屏入口。
- **真实实现**：后端 `Habit/HabitCheckin/FocusSession` + REST/sync + Flyway V2；Web `static/js/focus-habits.js`；Android Room v5、`FocusTimerService`、`FocusScreen`、`HabitScreen` 与导航接入。
