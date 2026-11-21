# Web 端 UI 原型

CloudTodo Web 端的页面原型：纯静态、零依赖，**双击 `web/index.html` 即可打开**（或用 VSCode Live Preview / 任意静态服务器托管），无需启动后端。

## 与真实代码的对应关系

| 原型文件 | 对应真实实现 | 说明 |
| --- | --- | --- |
| `web/index.html` | `backend/src/main/resources/static/index.html` | DOM 结构 1:1，元素 id 一致；仅多出左下角「原型」工具栏 |
| `web/css/styles.css` | `static/css/styles.css` | 原样拷贝；样式改动先在这里改 |
| `web/css/proto.css` | 无对应 | 仅原型工具栏样式，不属于真实 UI |
| `web/js/app.js` | `static/js/app.js` | 交互行为 1:1 的纯前端模拟版，无网络请求 |
| `web/js/emoji-data.js` | `static/js/emoji-data.js` | 原样拷贝 |

## 修改流程（约定）

1. 任何页面改动（结构 / 样式 / 交互），**先改本原型**；
2. 让用户打开原型确认效果；
3. 确认后再把改动同步实现到 `backend/src/main/resources/static/` 真实代码，保持两边一致。

## 原型说明

- 内置模拟数据（任务 / 清单 / 分组 / 步骤 / 附件 / API Key），日期相对「今天」生成，**刷新页面即重置**。
- 主题默认浅色；右上角 🌓 按钮循环「跟随系统 → 浅色 → 深色」。
- 左下角「原型」工具栏可快速切换 登录页 / 主界面 / 重置数据（非真实 UI）。
- 登录 / 注册、同步、通知、附件下载均为模拟交互，不发起任何网络请求。

## 与真实实现的已知差异

- 日历视图与任务时间（截止日期/任务时间/结束时间/提醒解耦、月/周双视图、拖选创建、拖拽改期、创建弹窗步骤）已于 2026-11-21 **同步到真实代码**（`backend/src/main/resources/static/` + 后端 `dueTime/dueEndTime` 字段与 `view=calendar` 接口），本原型仍保留同期交互供对照。
- 排序下拉菜单会高亮当前排序项（真实代码暂未同步该高亮，属原型先行的小修正）。
- 快速添加：原型内**模拟解析日期+时间**；真实环境由 `POST /api/tasks/parse-smart` 解析（时间已落 `dueTime`，不再自动设置提醒）。
- 附件「下载」仅弹提示；「上传文件」使用真实文件名/大小做本地展示。
- 真实代码中清单删除（`deleteList`）尚未接入任何 UI 按钮，原型保持一致；如需补充该功能，先在原型上确认再实现。
