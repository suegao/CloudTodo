# Android 前台服务类型与 Google Play 申报（专注计时 / 白噪音）

本文整理 `FocusTimerService`（番茄钟 + 白噪音）使用「前台服务」在 **Android 14+ 的合规要求**、**上架 Google Play 时需要提交的申报材料**，以及**不想冒审核风险时的替代方案**。目的是让后续维护的人不用再翻 Android 文档和 Play 政策来回确认。

- 相关代码：`android/app/src/main/AndroidManifest.xml`、`android/app/src/main/java/com/cloudtodo/android/focus/FocusTimerService.kt`
- 当前构建参数：`compileSdk = 35`、`targetSdk = 35`、`minSdk = 26`

---

## 1. 结论速览

| 场景 | 需要做什么 |
|---|---|
| 自建服务器 + 自己 sideload / 内部分发（不上架 Play） | **什么都不用改**，代码保持现状即可 |
| 上架 Google Play（含 Google Play 内测/封闭测试） | 代码**也不用改**，但必须在 Play Console 申报「Foreground service types」，填本文件第 3 节的用途说明；首次提交会触发人工审核 |
| 申报被拒 / 不想承担审核风险 | 按第 4 节「方案 B」改造：计时不再依赖前台服务，白噪音单独用 `mediaPlayback` 类型 |

> 一句话：`specialUse` 不是「代码没写对」，而是「Play 要求你在控制台说明为什么没有更合适的类型」。

---

## 2. Android 14+ 的规则与当前实现对照

从 Android 14（API 34）开始：

1. `startForeground()` 必须在清单里声明 `android:foregroundServiceType`，否则抛 `MissingForegroundServiceTypeException`。
2. 每个类型对应一个 `FOREGROUND_SERVICE_<TYPE>` 权限，漏声明会抛 `SecurityException`。
3. 类型必须与真实用途一致，**不得为了绕开限制挑一个宽松的类型**；Play 会按类型审核。

当前实现的 4 处声明（缺一不可）：

| 位置 | 内容 | 作用 |
|---|---|---|
| `AndroidManifest.xml` | `<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />` | 启动前台服务的总开关（API 28+ 必需） |
| `AndroidManifest.xml` | `<uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />` | `specialUse` 类型专属权限（API 34 必需） |
| `AndroidManifest.xml` | `android:foregroundServiceType="specialUse"` | 声明服务类型 |
| `AndroidManifest.xml` | `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="pomodoro_timer_and_white_noise" />` | 该类型的子用途说明，Play 审核与系统都会读取 |

代码侧：`FocusTimerService.onCreate()` 里调用两参 `startForeground(NOTIFICATION_ID, notification)`。在 API 34 上这会自动使用清单声明的类型，**不需要**改成 `ServiceCompat.startForeground(..., ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)`；只有「同一服务运行期要切换类型」时才需要三参/`ServiceCompat` 写法。

---

## 3. 上架 Google Play 的申报步骤

Play Console → **应用内容（App content）** → **Foreground service types** → 勾选 `Other / special use`（对应 `specialUse`）→ 填写用途说明 → 提交。首次提交会人工审核；通过后版本更新沿用该声明。

可直接粘贴的用途说明：

> **中文**
> 本应用的前台服务用于「番茄钟专注计时」。用户在应用内启动一次 25/5/15 分钟的专注或休息倒计时后，服务在通知栏常驻显示剩余时间，并在计时结束时写入专注记录、发出完成提醒；用户可同时开启应用内置的白噪音（本地生成的噪声循环播放）。该能力无法用 WorkManager 或普通定时任务替代：整段计时期间需要保持逐秒可读的计时状态，且白噪音需要持续音频播放。用户结束或完成计时后服务立即停止，不会常驻。

> **English**
> This foreground service implements an in-app Pomodoro focus timer. After the user starts a 25/5/15-minute focus or break session, the service keeps a persistent notification with the remaining time and, when the countdown ends, persists the focus record and shows a completion alert. The same service also plays locally synthesized white noise while the user enables it. This cannot be replaced by WorkManager or a plain scheduled job, because the timer state must stay readable for the whole session and white noise requires continuous audio playback. The service stops as soon as the user ends or completes the session.

常见被拒/被要求整改的原因：

- 申报的用途与实际运行行为不一致（例如服务在后台长期运行但没有对应可见功能）。
- 用 `specialUse` 去做本可以用 `AlarmManager` / `WorkManager` 完成的「定时提醒」类需求。
- 通知不可见或缺少持续运行的用户可见反馈（本应用有常驻通知，符合要求）。
- `targetSdk` 升级后没有重新提交申报表。

---

## 4. 方案 B：计时去前台服务化（可选，零审核风险）

目标：让「计时」不再需要前台服务，只有「白噪音播放」使用前台服务，而播放音频用 `mediaPlayback` 类型是 Play 明确允许、无需额外申报的用途。

### 4.1 改造后的职责划分

| 能力 | 现在 | 方案 B |
|---|---|---|
| 倒计时状态 | 前台服务每秒 tick | 状态存 `FocusTimerStore`（已有），UI 按 `endAtMillis` 自己倒数；`FocusTimerService.state` 改为由 Store 的 Flow 驱动 |
| 通知栏倒计时 | 服务每秒 `notify` | 普通常驻通知 + `setUsesChronometer(true).setChronometerCountDown(true).setWhen(endAtMillis)`，由系统渲染，无需服务 |
| 计时结束 | 服务内 `complete()` | `AlarmManager.setWindow(RTC_WAKEUP, endAtMillis, 60_000L, pendingIntent)` + 新 `FocusAlarmReceiver`（写法参照现有 `ReminderReceiver`）→ 写记录 + 完成通知 |
| 白噪音 | 与计时同服务 | 独立 `FocusNoiseService`，`foregroundServiceType="mediaPlayback"`，只在「运行中 + noiseEnabled」时启动，暂停/关闭/结束时停止 |
| 进程被杀后恢复 | `settleIfNeeded` 补结算 | 保持不变；闹钟本身也能在进程被杀后触发 `FocusAlarmReceiver` |

### 4.2 清单改动

```xml
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
<!-- 删除：FOREGROUND_SERVICE_SPECIAL_USE 与 <property ...FGS_SUBTYPE.../> -->

<service
    android:name=".focus.FocusNoiseService"
    android:exported="false"
    android:foregroundServiceType="mediaPlayback" />

<receiver android:name=".focus.FocusAlarmReceiver" android:exported="false" />
```

### 4.3 代价（需要产品侧接受）

- **结束提醒精度**：不申请 `SCHEDULE_EXACT_ALARM`（该权限在 Play 同样有单独政策，只有闹钟/日历类应用好申请）时，只能用 `setWindow` 的窗口闹钟，完成提醒可能晚于精确时间几十秒到 1 分钟；Doze 深度休眠下偏差更大。
- **通知栏秒级跳动**：依赖系统 chronometer 渲染，部分厂商定制系统（国产 ROM）在省电模式下可能冻结 chronometer 刷新，需要真机验证。
- **改动面较大**：`FocusTimerService`（约 470 行）拆成「闹钟 receiver + 白噪音服务 + Store 驱动状态」，`MainViewModel` / `FocusScreen` 的计时来源要跟着改。

### 4.4 验收清单（方案 B 落地时逐条过）

1. 开始专注 → 通知栏出现倒计时并随系统刷新；锁屏后仍可见。
2. 杀进程（最近任务划掉）→ 到点仍能收到完成通知，且记录已写入本地 dirty 队列。
3. 飞行模式 + 结束 → 记录保留在本地，联网后经 sync 上送。
4. 暂停 → 通知栏计时停止；继续 → 从剩余时间继续。
5. 开启白噪音 → 出现 `mediaPlayback` 类型的第二个前台服务通知；关闭/暂停/结束立即停止播放与通知。
6. 白噪音播放时接电话/其它 App 播放音乐 → 按音频焦点策略自动停止（沿用现有 `OnAudioFocusChangeListener`）。
7. 定时器运行中重启手机 → 走 `settleIfNeeded` 补结算，不产生重复记录。

---

## 5. 自查清单（后续维护必看）

- 新增任何前台服务时：清单类型 + 对应 `FOREGROUND_SERVICE_<TYPE>` 权限 + `startForeground` 调用三者必须齐。
- 升级 `targetSdk` 后：重新确认 Play 申报表仍有效，必要时重新提交。
- 不要把「定时提醒」「周期同步」做成前台服务，用 `AlarmManager` / `WorkManager`（任务提醒已经这么做，见 `ReminderScheduler`）。
- 前台服务的通知必须是用户可感知的持续反馈（倒计时、播放状态），不能是空白通知。
