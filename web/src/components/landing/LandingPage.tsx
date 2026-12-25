import {
  Bell,
  CalendarDays,
  CheckCircle2,
  CloudCog,
  FolderKanban,
  Hash,
  ListChecks,
  Moon,
  Paperclip,
  RefreshCw,
  Sparkles,
  Sun,
  Terminal,
  Timer,
  Zap,
} from 'lucide-react';
import { Button } from '@/components/ui/button';
import { useAppStore } from '@/store/useAppStore';

const FEATURES = [
  { icon: Sun, title: '我的一天', desc: '每天聚焦重要事务，智能建议今日待办，一键加入计划' },
  { icon: CalendarDays, title: '日历视图', desc: '月 / 周 / 日 / 议程四视图，拖拽任务即可改期' },
  { icon: Zap, title: '快速添加', desc: '「明天下午3点开会 #标签 @清单 ! 每周三」一步智能解析' },
  { icon: FolderKanban, title: '清单与分组', desc: '自定义清单颜色与 Emoji 图标，文件夹层级归类' },
  { icon: ListChecks, title: '步骤与重复', desc: '任务拆解子步骤跟踪进度，重复任务完成后自动生成下一次' },
  { icon: Paperclip, title: '附件管理', desc: '任务级附件上传下载，支持本地磁盘与 MinIO 对象存储' },
  { icon: Timer, title: '专注与习惯', desc: '番茄钟 + 白噪音，每日习惯打卡与连续天数统计' },
  { icon: Moon, title: '深色模式', desc: '跟随系统自动切换主题，支持三档基础字号' },
  { icon: RefreshCw, title: '多端同步', desc: '基于 updatedAt 的增量同步，离线也能安心记录' },
  { icon: Terminal, title: 'MCP / AI 接入', desc: '内置 MCP 服务端与 API Key 管理，AI 助手可直接操作待办' },
];

export function LandingPage() {
  const setAuthScreen = useAppStore((s) => s.setAuthScreen);

  return (
    <div className="min-h-screen bg-background">
      {/* 顶部导航 */}
      <header className="sticky top-0 z-30 border-b border-border/60 bg-background/80 backdrop-blur">
        <div className="mx-auto flex h-16 w-full max-w-6xl items-center justify-between px-5">
          <div className="flex items-center gap-2 text-lg font-semibold">
            <span className="text-2xl leading-none">🍁</span>
            <span>枫哥待办</span>
          </div>
          <nav className="flex items-center gap-2">
            <Button variant="ghost" onClick={() => setAuthScreen('auth', 'login')}>
              登录
            </Button>
            <Button onClick={() => setAuthScreen('auth', 'register')}>开始使用</Button>
          </nav>
        </div>
      </header>

      <main>
        {/* Hero */}
        <section className="relative overflow-hidden">
          <div
            className="pointer-events-none absolute inset-0 -z-10"
            style={{
              background:
                'radial-gradient(60% 50% at 50% 0%, hsl(var(--primary) / 0.14), transparent 70%)',
            }}
          />
          <div className="mx-auto flex max-w-6xl flex-col items-center px-5 pb-10 pt-16 text-center sm:pt-24">
            <span className="mb-5 inline-flex items-center gap-2 rounded-full border bg-background/70 px-3 py-1 text-xs font-medium text-muted-foreground shadow-sm">
              <Sparkles className="h-3.5 w-3.5 text-primary" />
              Web 端全新重构 · React + shadcn/ui
            </span>
            <h1 className="max-w-3xl text-balance text-4xl font-bold tracking-tight sm:text-5xl">
              轻松管理每一天的待办事项
            </h1>
            <p className="mt-4 max-w-2xl text-balance text-base text-muted-foreground sm:text-lg">
              简洁高效的跨平台待办应用 · Web 与 Android 多端云同步 · 支持自托管部署与 AI 助手接入
            </p>
            <div className="mt-8 flex flex-wrap items-center justify-center gap-3">
              <Button size="lg" onClick={() => setAuthScreen('auth', 'register')}>
                免费开始 →
              </Button>
              <Button size="lg" variant="outline" onClick={() => setAuthScreen('auth', 'login')}>
                登录
              </Button>
            </div>

            {/* 产品示意图（纯 CSS 迷你主界面） */}
            <div className="mt-14 w-full max-w-4xl overflow-hidden rounded-2xl border bg-card shadow-2xl">
              <div className="flex items-center gap-1.5 border-b bg-muted/50 px-4 py-3">
                <span className="h-2.5 w-2.5 rounded-full bg-red-400/80" />
                <span className="h-2.5 w-2.5 rounded-full bg-amber-400/80" />
                <span className="h-2.5 w-2.5 rounded-full bg-emerald-400/80" />
                <span className="ml-3 text-xs text-muted-foreground">localhost:8080 · 自托管</span>
              </div>
              <div className="grid grid-cols-[180px_1fr] text-left sm:grid-cols-[210px_1fr]">
                <div className="hidden flex-col gap-1 border-r bg-sidebar p-3 text-sm text-sidebar-foreground sm:flex">
                  <div className="mb-2 px-2 text-sm font-semibold">🍁 枫哥待办</div>
                  {[
                    { icon: Sun, label: '我的一天' },
                    { icon: Sparkles, label: '重要' },
                    { icon: CalendarDays, label: '已计划' },
                    { icon: CheckCircle2, label: '所有任务' },
                  ].map(({ icon: Icon, label }, i) => (
                    <div
                      key={label}
                      className={`flex items-center gap-2 rounded-md px-2 py-1.5 text-[13px] ${
                        i === 0 ? 'bg-accent font-medium text-accent-foreground' : 'text-muted-foreground'
                      }`}
                    >
                      <Icon className="h-4 w-4" />
                      {label}
                    </div>
                  ))}
                  <div className="mt-3 px-2 text-[11px] font-medium uppercase tracking-wide text-muted-foreground">
                    我的清单
                  </div>
                  {['工作', '生活'].map((label) => (
                    <div key={label} className="flex items-center gap-2 rounded-md px-2 py-1.5 text-[13px] text-muted-foreground">
                      <Hash className="h-4 w-4" />
                      {label}
                    </div>
                  ))}
                </div>
                <div className="p-4 sm:p-6">
                  <div className="mb-4 flex items-center gap-2">
                    <span className="text-lg font-semibold">我的一天</span>
                    <span className="text-xs text-muted-foreground">今天</span>
                  </div>
                  <div className="mb-4 flex items-center gap-2 rounded-lg border bg-background px-3 py-2 text-sm text-muted-foreground">
                    <span className="text-primary">＋</span>
                    添加任务：明天下午3点开会 #工作 ! 每周三
                  </div>
                  {[
                    { title: '整理季度 OKR 材料', chip: '工作', done: false },
                    { title: '下午 3 点 · 项目评审会', chip: '提醒', done: false },
                    { title: '晨跑 5 公里', chip: '', done: true },
                    { title: '给阳台的花浇水', chip: '', done: false },
                  ].map(({ title, chip, done }) => (
                    <div key={title} className="flex items-center gap-3 border-b border-border/50 py-2.5 last:border-0">
                      <span
                        className={`flex h-4 w-4 items-center justify-center rounded-full border ${
                          done ? 'border-primary bg-primary text-[10px] text-primary-foreground' : 'border-muted-foreground/40'
                        }`}
                      >
                        {done ? '✓' : ''}
                      </span>
                      <span className={`flex-1 text-sm ${done ? 'text-muted-foreground line-through' : ''}`}>{title}</span>
                      {chip ? (
                        <span className="rounded-full bg-muted px-2 py-0.5 text-[11px] text-muted-foreground">{chip}</span>
                      ) : null}
                    </div>
                  ))}
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* 特性 */}
        <section className="mx-auto max-w-6xl px-5 py-16 sm:py-20">
          <h2 className="mb-8 text-center text-2xl font-semibold tracking-tight">核心功能</h2>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-5">
            {FEATURES.map(({ icon: Icon, title, desc }) => (
              <div
                key={title}
                className="rounded-xl border bg-card p-5 shadow-sm transition-shadow hover:shadow-md"
              >
                <div className="mb-3 flex h-9 w-9 items-center justify-center rounded-lg bg-accent text-accent-foreground">
                  <Icon className="h-5 w-5" />
                </div>
                <h3 className="text-sm font-semibold">{title}</h3>
                <p className="mt-1.5 text-[13px] leading-relaxed text-muted-foreground">{desc}</p>
              </div>
            ))}
          </div>
        </section>

        <section className="border-y bg-muted/30">
          <div className="mx-auto flex max-w-6xl flex-col items-center gap-3 px-5 py-12 text-center">
            <CloudCog className="h-8 w-8 text-primary" />
            <h2 className="text-xl font-semibold">开源自托管 · 数据掌握在自己手里</h2>
            <p className="max-w-xl text-sm text-muted-foreground">
              单 Jar 一键启动 Web 端与 MCP 服务端，支持本地磁盘或 MinIO 对象存储附件，亦可开启 Pro 会员扩展云存储配额。
            </p>
            <Button className="mt-2" onClick={() => setAuthScreen('auth', 'register')}>
              立即开始
            </Button>
          </div>
        </section>
      </main>

      <footer className="mx-auto max-w-6xl px-5 py-10 text-center text-xs text-muted-foreground">
        <div className="flex flex-wrap items-center justify-center gap-4">
          <span className="inline-flex items-center gap-1">
            <Bell className="h-3.5 w-3.5" />
            浏览器任务提醒
          </span>
          <span>枫哥待办 — 跨平台待办 · 开源自托管 · 内置 MCP 接口，可接入 AI 助手</span>
        </div>
      </footer>
    </div>
  );
}
