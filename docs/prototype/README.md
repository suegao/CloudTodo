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
| `web/index.html` | `backend/src/main/resources/static/index.html` | DOM 结构 1:1，元素 id 一致；仅多出右下角「原型」工具栏 |
| `web/css/styles.css` | `static/css/styles.css` | 原样拷贝；样式改动先在这里改 |
| `web/css/proto.css` | 无对应 | 仅原型工具栏样式，不属于真实 UI |
| `web/js/app.js` | `static/js/app.js` | 交互行为 1:1 的纯前端模拟版，无网络请求 |
| `web/js/emoji-data.js` | `static/js/emoji-data.js` | 原样拷贝 |

## 原型说明

- 内置模拟数据（任务 / 清单 / 分组 / 步骤 / 附件 / API Key），日期相对「今天」生成，**刷新页面即重置**。
- 主题默认浅色；右上角 🌓 按钮循环「跟随系统 → 浅色 → 深色」。
- 左下角「原型」工具栏可快速切换 登录页 / 主界面 / 介绍页 / 重置数据（非真实 UI）。
- 默认打开为**未登录介绍页（Landing）**：品牌位 + 主视觉标语 + 纯 CSS 绘制的产品界面示意 + 核心功能卡片（含 MCP/AI 接入）+ 页脚；点「登录 / 开始使用」进入登录/注册视图。真实代码行为一致：未登录访问 `/` 即展示介绍页。
- Web 界面展示名为「枫哥待办」（logo 🍁），代码 / 仓库名仍为 CloudTodo。
- 登录 / 注册、同步、通知、附件下载均为模拟交互，不发起任何网络请求。

## 与真实实现的已知差异

- 日历视图与任务时间（截止日期/任务时间/结束时间/提醒解耦、月/周双视图、拖选创建、拖拽改期、创建弹窗步骤）已于 2026-11-21 **同步到真实代码**（`backend/src/main/resources/static/` + 后端 `dueTime/dueEndTime` 字段与 `view=calendar` 接口），本原型仍保留同期交互供对照。
- 排序下拉菜单会高亮当前排序项（真实代码暂未同步该高亮，属原型先行的小修正）。
- 快速添加：原型内**模拟解析日期+时间**；真实环境由 `POST /api/tasks/parse-smart` 解析（时间已落 `dueTime`，不再自动设置提醒）。
- 附件「下载」仅弹提示；「上传文件」使用真实文件名/大小做本地展示。
- 真实代码中清单删除（`deleteList`）尚未接入任何 UI 按钮，原型保持一致；如需补充该功能，先在原型上确认再实现。

---

# Android 端原型（`android/`）

> 2026-11-21 新增。模拟 Compose 界面供确认后再编码；模拟数据与 Web 原型同源（相同任务 / 清单 / 分组）。

## 与真实代码的对应关系

| 原型部分 | 对应真实实现 | 说明 |
| --- | --- | --- |
| 登录 / 注册页 | `ui/screens/LoginScreen.kt` | 服务器地址 / 邮箱 / 密码 / 昵称（注册模式）、显示密码切换 |
| 主界面（抽屉 + 任务列表） | `ui/screens/MainScreen.kt` | 智能列表 + 分组清单抽屉、搜索栏、建议区、任务卡片 chips、Extended FAB |
| 任务详情页 | `ui/screens/TaskDetailScreen.kt` | 标题 / 完成 / 我的一天 / 清单 / 截止 / 提醒 / 重复 / 备注 / 步骤 / 附件 / 删除 |
| `css/android.css` | `ui/theme/Theme.kt` | 全部颜色取自该文件的浅色 / 深色两套 Material 3 色板；状态栏同真实 App（primary） |
| `js/mock-data.js` | — | 模拟数据（与 Web 原型 seed 同源，日期相对今天） |
| `css/proto.css` + 工具栏 | 无对应 | 仅原型预览用（登录页 / 主界面 / 任务详情 / 深浅色 / 重置数据） |

## 提案功能（2026-11-21 已确认并同步实现到 Compose 代码）

1. **日历视图（月 / 周）**：抽屉新增「🗓 日历」入口，对齐 Web 端已有的日历。月视图点日期新建、点任务打开详情；周视图含全天行、24 小时槽、按起止时间定位的事件块与当前时刻红线。**移动端用点击代替 Web 端的拖选创建 / 拖拽改期**（触屏拖拽在 Compose 中成本高，先按点击交互实现）。→ 已实现 `ui/screens/CalendarView.kt`。
2. **任务起止时间字段**：详情页在截止日期下方新增「任务时间 / 结束时间」两行（对应后端 `dueTime` / `dueEndTime`，Web 端已同步）；列表卡片的时间 chip 显示 `15:00–17:00`。→ 已实现（`TaskEntity`/`TaskDetailScreen`/`buildTaskChips`）。
3. **抽屉智能列表计数角标**：我的一天 / 重要 / 已完成 / 回收站显示数量（Web 端已有）。→ 已实现（`observeCounts` + `NavigationDrawerItem.badge`）。
4. **新建清单走「清单编辑」弹窗**：真实代码 `onCreateList` 误开「添加任务」对话框的 bug 已修复，与原型一致。
5. **排序菜单高亮当前项**：真实代码本就有 ✓ 高亮，无需改动。

## 与真实实现的已知差异

- 登录后默认进入「我的一天」；智能语法添加任务原型为**本地模拟解析**，真实 App 优先调 `POST /api/tasks/parse-smart`，离线回退本地简易解析。
- 日期 / 时间选择器为 Material 组件的简化版（点选式），交互细节以 Compose `DatePicker` / `TimePicker` 实现为准。
- 同步、通知、附件下载在原型中为模拟交互；真实 App 为离线优先（Room 缓存 + dirty 队列 + LWW 同步）。
- 深浅色由工具栏切换模拟（真实 App 跟随系统）。
