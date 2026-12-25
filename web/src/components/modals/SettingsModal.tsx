import { useCallback, useEffect, useState, type ReactNode } from 'react';
import {
  Bell,
  Check,
  Copy,
  Info,
  KeyRound,
  LogOut,
  Monitor,
  Moon,
  Palette,
  RefreshCw,
  Send,
  Sparkles,
  Sun,
  User as UserIcon,
  Volume2,
} from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import { Dialog, DialogContent, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { Progress } from '@/components/ui/progress';
import { Switch } from '@/components/ui/switch';
import { Badge } from '@/components/ui/badge';
import { StorageBadge } from '@/components/common/StorageBadge';
import { confirmDialog } from '@/components/common/ConfirmDialog';
import { api, ApiError } from '@/lib/api';
import {
  notificationPermission,
  notificationsSupported,
  requestNotificationPermission,
  testNotification,
} from '@/lib/notifications';
import { cn, fmtLocalDate, fmtLocalDateTime, fmtPriceYuan, fmtQuotaBytes, fmtSize, fmtTime } from '@/lib/utils';
import { useAppStore, type FontSizeKey, type SettingsTab, type ThemeMode } from '@/store/useAppStore';
import type { ApiKeyCreated, ApiKeyItem, Entitlement, LicenseInfo, OrderCreated, Product } from '@/types/api';

const NAV_ITEMS: Array<{ key: SettingsTab; label: string; icon: typeof Palette }> = [
  { key: 'appearance', label: '外观', icon: Palette },
  { key: 'notifications', label: '提醒通知', icon: Bell },
  { key: 'account', label: '账号与同步', icon: UserIcon },
  { key: 'apikey', label: 'API Key', icon: KeyRound },
  { key: 'billing', label: '会员与存储', icon: Sparkles },
  { key: 'about', label: '关于', icon: Info },
];

const THEME_OPTIONS: Array<{ key: ThemeMode; label: string; icon: typeof Sun }> = [
  { key: 'auto', label: '跟随系统', icon: Monitor },
  { key: 'light', label: '浅色', icon: Sun },
  { key: 'dark', label: '深色', icon: Moon },
];

const FONT_OPTIONS: Array<{ key: FontSizeKey; label: string }> = [
  { key: 'small', label: '小' },
  { key: 'normal', label: '标准' },
  { key: 'large', label: '大' },
];

async function copyText(text: string, okMsg = '已复制到剪贴板') {
  if (!text) return;
  try {
    if (!navigator.clipboard || !navigator.clipboard.writeText) throw new Error('no clipboard');
    await navigator.clipboard.writeText(text);
    toast.success(okMsg);
  } catch {
    toast.error('复制失败，请手动选中复制');
  }
}

function ChoiceButton({
  active,
  onClick,
  children,
}: {
  active: boolean;
  onClick: () => void;
  children: ReactNode;
}) {
  return (
    <button
      type="button"
      aria-pressed={active}
      onClick={onClick}
      className={cn(
        'inline-flex items-center gap-1.5 rounded-lg border px-3 py-2 text-sm transition',
        active ? 'border-primary bg-primary/8 font-medium text-primary' : 'hover:border-primary/40',
      )}
    >
      {children}
    </button>
  );
}

function Row({ label, children, hint }: { label: string; children?: ReactNode; hint?: string }) {
  return (
    <div className="flex items-center justify-between gap-4 border-b py-2.5 last:border-b-0">
      <div className="min-w-0">
        <div className="text-sm">{label}</div>
        {hint && <div className="mt-0.5 text-[11px] text-muted-foreground">{hint}</div>}
      </div>
      <div className="shrink-0 text-sm text-muted-foreground">{children}</div>
    </div>
  );
}

/** 设置弹窗：外观 / 提醒通知 / 账号与同步 / API Key（含 Pro 引导）/ 会员与存储 / 关于 */
export function SettingsModal() {
  const open = useAppStore((s) => s.settingsOpen);
  if (!open) return null;
  return <SettingsModalInner />;
}

function SettingsModalInner() {
  const tab = useAppStore((s) => s.settingsTab);
  const setTab = useAppStore((s) => s.setSettingsTab);
  const closeSettings = useAppStore((s) => s.closeSettings);
  const user = useAppStore((s) => s.user);
  const sync = useAppStore((s) => s.sync);
  const prefs = useAppStore((s) => s.prefs);
  const setPrefs = useAppStore((s) => s.setPrefs);
  const syncNow = useAppStore((s) => s.syncNow);
  const logout = useAppStore((s) => s.logout);
  const entitlement = useAppStore((s) => s.entitlement);
  const setEntitlement = useAppStore((s) => s.setEntitlement);

  // API Key 状态
  const [keys, setKeys] = useState<ApiKeyItem[]>([]);
  const [keyName, setKeyName] = useState('');
  const [createdKey, setCreatedKey] = useState<ApiKeyCreated | null>(null);
  const [keyBusy, setKeyBusy] = useState(false);

  // 商业化状态
  const [products, setProducts] = useState<Product[]>([]);
  const [billingError, setBillingError] = useState('');
  const [redeemCode, setRedeemCode] = useState('');
  const [redeemBusy, setRedeemBusy] = useState(false);
  const [buyingId, setBuyingId] = useState<string | null>(null);

  // 通知权限状态（触发重渲染）
  const [, setNotifyTick] = useState(0);
  const [notifyBusy, setNotifyBusy] = useState(false);

  const refreshBilling = useCallback(async () => {
    try {
      const [ent, prods] = await Promise.all([
        api<Entitlement>('/api/billing/entitlement'),
        api<Product[]>('/api/billing/products'),
      ]);
      setEntitlement(ent);
      setProducts(Array.isArray(prods) ? prods : []);
      setBillingError('');
    } catch (e) {
      setBillingError('加载权益信息失败: ' + (e instanceof Error ? e.message : '未知错误'));
    }
  }, [setEntitlement]);

  const refreshKeys = useCallback(async () => {
    try {
      const list = await api<ApiKeyItem[]>('/api/keys');
      setKeys(Array.isArray(list) ? list : []);
    } catch (e) {
      // 非 Pro 用户查询 Key 列表仍可查看/吊销已有 Key；仅真实错误提示
      if (e instanceof ApiError && e.status !== 403) toast.error(e.message);
    }
  }, []);

  useEffect(() => {
    void refreshBilling();
  }, [refreshBilling]);

  useEffect(() => {
    if (tab === 'apikey' || tab === 'billing') {
      void refreshBilling();
      void refreshKeys();
    }
    if (tab === 'notifications') setNotifyTick((n) => n + 1);
  }, [tab, refreshBilling, refreshKeys]);

  const hasPro = !!entitlement?.proLifetime;

  async function handleCreateKey() {
    const name = keyName.trim();
    if (!name) {
      toast.error('请填写名称');
      return;
    }
    setKeyBusy(true);
    try {
      const created = await api<ApiKeyCreated>('/api/keys', { method: 'POST', body: { name } });
      setKeyName('');
      setCreatedKey(created);
      await refreshKeys();
      toast.success('Key 已创建，请立即复制保存');
    } catch (e) {
      if (e instanceof ApiError && e.code === 'PRO_REQUIRED') {
        toast.error('创建 API Key 需要开通 Pro 永久买断版');
        void refreshBilling();
      } else {
        toast.error(e instanceof Error ? e.message : '创建失败');
      }
    } finally {
      setKeyBusy(false);
    }
  }

  async function handleRevokeKey(id: string) {
    const ok = await confirmDialog({
      title: '吊销这个 Key？',
      description: '使用它的 MCP 客户端将立即失去访问权限。',
      danger: true,
      confirmLabel: '吊销',
    });
    if (!ok) return;
    try {
      await api('/api/keys/' + encodeURIComponent(id), { method: 'DELETE' });
      await refreshKeys();
      toast.success('已吊销');
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '吊销失败');
    }
  }

  async function handleRedeem() {
    const code = redeemCode.trim();
    if (!code) {
      toast.error('请输入兑换码');
      return;
    }
    setRedeemBusy(true);
    try {
      const res = await api<{ entitlement?: Entitlement }>('/api/billing/redeem', {
        method: 'POST',
        body: { code },
      });
      setRedeemCode('');
      if (res?.entitlement) setEntitlement(res.entitlement);
      else await refreshBilling();
      toast.success('兑换成功，权益已生效');
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '兑换失败');
    } finally {
      setRedeemBusy(false);
    }
  }

  async function handleBuy(productId: string) {
    setBuyingId(productId);
    try {
      const res = await api<OrderCreated>('/api/billing/orders', {
        method: 'POST',
        body: { productId, channel: 'VIBEPAY' },
      });
      if (res?.payUrl) {
        window.open(res.payUrl, '_blank', 'noopener');
        toast.success('已创建订单，请在新页面完成付款');
      } else {
        toast.success('订单已创建: ' + (res?.order?.orderNo || ''));
      }
    } catch (e) {
      toast.error(e instanceof Error ? e.message : '下单失败');
    } finally {
      setBuyingId(null);
    }
  }

  async function handleEnableNotifications() {
    setNotifyBusy(true);
    try {
      const perm = await requestNotificationPermission();
      if (perm === 'granted') toast.success('任务提醒通知已开启');
      else if (perm === 'unsupported') toast.error('当前浏览器不支持通知');
      else toast.error('通知权限被拒绝');
      setNotifyTick((n) => n + 1);
    } finally {
      setNotifyBusy(false);
    }
  }

  async function handleTestNotification() {
    const res = await testNotification(prefs.notifySound);
    if (res === 'ok') toast.success('测试提醒已发送');
    else if (res === 'unsupported') toast.error('当前浏览器不支持通知');
    else toast.error('请先允许浏览器通知');
    setNotifyTick((n) => n + 1);
  }

  async function handleLogout() {
    const ok = await confirmDialog({
      title: '退出登录？',
      description: '不会删除本地数据；下次登录后重新同步。',
      confirmLabel: '退出登录',
      danger: true,
    });
    if (ok) await logout(true);
  }

  const perm = notificationPermission();
  const notifyLabel =
    perm === 'unsupported' ? '浏览器不支持' : perm === 'granted' ? '已开启' : perm === 'denied' ? '已被浏览器阻止' : '开启';

  const syncText =
    sync.status === 'syncing'
      ? '同步中…'
      : sync.status === 'offline'
        ? '离线（等待网络）'
        : sync.status === 'ok'
          ? `已同步 ${fmtTime(sync.lastSync)}`
          : '等待同步…';

  return (
    <Dialog open onOpenChange={(o) => !o && closeSettings()}>
      <DialogContent className="h-[600px] max-h-[88vh] w-[calc(100vw-2rem)] max-w-3xl p-0">
        <DialogHeader className="px-5 py-3.5">
          <DialogTitle>设置</DialogTitle>
        </DialogHeader>

        <div className="grid min-h-0 flex-1 grid-cols-[170px_1fr] overflow-hidden">
          {/* 左侧分类 */}
          <nav className="flex flex-col gap-0.5 border-r bg-muted/20 p-2" role="tablist" aria-label="设置分类">
            {NAV_ITEMS.map(({ key, label, icon: Icon }) => (
              <button
                key={key}
                type="button"
                role="tab"
                aria-selected={tab === key}
                onClick={() => setTab(key)}
                className={cn(
                  'flex items-center gap-2 rounded-md px-2.5 py-2 text-left text-sm transition',
                  tab === key ? 'bg-background font-medium text-foreground shadow-sm' : 'text-muted-foreground hover:bg-accent/60 hover:text-foreground',
                )}
              >
                <Icon className="h-4 w-4" />
                {label}
              </button>
            ))}
          </nav>

          {/* 右侧面板 */}
          <div className="min-h-0 overflow-y-auto px-5 py-4">
            {/* 外观 */}
            {tab === 'appearance' && (
              <div className="flex flex-col gap-5">
                <div>
                  <div className="mb-2 text-xs font-medium text-muted-foreground">主题模式</div>
                  <div className="flex flex-wrap gap-2">
                    {THEME_OPTIONS.map(({ key, label, icon: Icon }) => (
                      <ChoiceButton
                        key={key}
                        active={prefs.themeMode === key}
                        onClick={() => {
                          setPrefs({ themeMode: key });
                          toast(`主题已切换为「${label}」`);
                        }}
                      >
                        <Icon className="h-3.5 w-3.5" />
                        {label}
                      </ChoiceButton>
                    ))}
                  </div>
                </div>
                <div>
                  <div className="mb-2 text-xs font-medium text-muted-foreground">基础字号</div>
                  <div className="flex flex-wrap gap-2">
                    {FONT_OPTIONS.map(({ key, label }) => (
                      <ChoiceButton
                        key={key}
                        active={prefs.fontSize === key}
                        onClick={() => {
                          setPrefs({ fontSize: key });
                          toast(`基础字号已切换为「${label}」`);
                        }}
                      >
                        {label}
                      </ChoiceButton>
                    ))}
                  </div>
                </div>
                <div className="rounded-xl border bg-muted/20 p-4">
                  <div className="mb-1 text-[11px] text-muted-foreground">预览</div>
                  <div className="text-base font-semibold">把今天安排得井井有条</div>
                  <div className="mt-1 text-sm text-muted-foreground">标题、任务行与弹窗会随基础字号同步调整。</div>
                </div>
              </div>
            )}

            {/* 提醒通知 */}
            {tab === 'notifications' && (
              <div className="flex flex-col gap-2">
                <Row label="浏览器任务提醒" hint="提醒仅在本页面打开时检查；需要先授予浏览器通知权限。">
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={notifyBusy || perm === 'granted' || perm === 'unsupported' || perm === 'denied'}
                    onClick={() => void handleEnableNotifications()}
                  >
                    {notifyLabel}
                  </Button>
                </Row>
                <Row label="提醒声音">
                  <div className="flex items-center gap-2 text-muted-foreground">
                    <Volume2 className="h-3.5 w-3.5" />
                    <Switch
                      checked={prefs.notifySound}
                      onCheckedChange={(v) => setPrefs({ notifySound: v })}
                      aria-label="提醒声音"
                    />
                  </div>
                </Row>
                <Row label="每日待办摘要" hint="每天打开页面时提醒今日未完成任务数量">
                  <Switch
                    checked={prefs.notifySummary}
                    onCheckedChange={(v) => setPrefs({ notifySummary: v })}
                    aria-label="每日待办摘要"
                  />
                </Row>
                <div className="mt-2">
                  <Button variant="outline" size="sm" className="gap-1.5" onClick={() => void handleTestNotification()}>
                    <Send className="h-3.5 w-3.5" />
                    发送测试提醒
                  </Button>
                </div>
                {!notificationsSupported() && (
                  <p className="text-xs text-destructive">当前浏览器不支持系统通知，仅保留页面内提醒。</p>
                )}
              </div>
            )}

            {/* 账号与同步 */}
            {tab === 'account' && (
              <div className="flex flex-col gap-2">
                <div className="mb-1 text-xs font-medium text-muted-foreground">账号</div>
                <Row label="用户名">{user?.displayName || '—'}</Row>
                <Row label="邮箱">{user?.email || '—'}</Row>
                <div className="mb-1 mt-4 text-xs font-medium text-muted-foreground">同步</div>
                <Row label="当前状态">{syncText}</Row>
                <Row label="自动同步" hint="每 30 秒自动增量拉取，并在操作后立即同步">
                  <Switch
                    checked={prefs.autoSync}
                    onCheckedChange={(v) => {
                      setPrefs({ autoSync: v });
                      toast(`自动同步已${v ? '开启' : '关闭'}`);
                    }}
                    aria-label="自动同步"
                  />
                </Row>
                <div className="mt-2 flex flex-wrap gap-2">
                  <Button variant="outline" size="sm" className="gap-1.5" disabled={sync.syncing} onClick={() => void syncNow(true)}>
                    <RefreshCw className={cn('h-3.5 w-3.5', sync.syncing && 'animate-spin')} />
                    立即同步
                  </Button>
                  <Button variant="outline" size="sm" className="gap-1.5 text-destructive hover:bg-destructive/10 hover:text-destructive" onClick={() => void handleLogout()}>
                    <LogOut className="h-3.5 w-3.5" />
                    退出登录
                  </Button>
                </div>
                <p className="mt-2 text-[11px] text-muted-foreground">
                  数据通过 /api/sync 基于 updatedAt 水位线增量同步；离线时操作会在网络恢复后继续。
                </p>
              </div>
            )}

            {/* API Key */}
            {tab === 'apikey' && (
              <div className="flex flex-col gap-3">
                {!hasPro && (
                  <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-primary/30 bg-primary/5 p-3">
                    <div className="min-w-0">
                      <div className="text-sm font-medium">MCP 与 API Key 为 Pro 永久买断版专属功能</div>
                      <div className="mt-0.5 text-xs text-muted-foreground">
                        已有 Key 仍可查看或吊销；开通 Pro 后可创建新 Key 并接入 MCP。
                      </div>
                    </div>
                    <Button size="sm" onClick={() => setTab('billing')}>
                      前往开通 Pro
                    </Button>
                  </div>
                )}

                <p className="text-xs text-muted-foreground">
                  Key 用于 MCP 客户端接入（如 Claude Code / Cherry Studio），长期有效、可随时吊销。仅能访问 MCP 端点，请妥善保管。
                </p>

                {createdKey && (
                  <div className="rounded-xl border border-emerald-500/40 bg-emerald-500/5 p-3">
                    <div className="flex items-center gap-1.5 text-sm font-medium text-emerald-600 dark:text-emerald-400">
                      <Check className="h-4 w-4" />
                      已创建「{createdKey.name}」，完整 Key 仅此一次展示
                    </div>
                    <div className="mt-2 flex items-center gap-2">
                      <code className="min-w-0 flex-1 overflow-x-auto whitespace-nowrap rounded-md bg-background px-2 py-1.5 font-mono text-xs">
                        {createdKey.key}
                      </code>
                      <Button variant="outline" size="sm" className="shrink-0 gap-1.5" onClick={() => void copyText(createdKey.key)}>
                        <Copy className="h-3.5 w-3.5" />
                        复制
                      </Button>
                    </div>
                    <div className="mt-2 text-[11px] text-muted-foreground">
                      MCP 客户端配置 HTTP 头：<code className="rounded bg-muted px-1">Authorization: Bearer &lt;Key&gt;</code>
                    </div>
                    <div className="mt-1.5 text-[11px] text-amber-600 dark:text-amber-400">
                      关闭弹窗后无法再次查看，请先复制保存。
                    </div>
                  </div>
                )}

                {keys.length === 0 ? (
                  <div className="rounded-lg border border-dashed px-3 py-6 text-center text-xs text-muted-foreground">
                    还没有 API Key，创建一个供 MCP 客户端接入使用。
                  </div>
                ) : (
                  <div className="flex flex-col gap-1.5">
                    {keys.map((k) => (
                      <div key={k.id} className="flex items-center gap-3 rounded-lg border bg-card px-3 py-2">
                        <div className="min-w-0 flex-1">
                          <div className="truncate text-sm font-medium">{k.name}</div>
                          <div className="text-[11px] text-muted-foreground">
                            {k.keyPrefix}… · 创建于 {fmtLocalDate(k.createdAt)}
                            {k.lastUsedAt ? ` · 最近使用 ${fmtLocalDateTime(k.lastUsedAt)}` : ''}
                          </div>
                        </div>
                        <Button
                          variant="outline"
                          size="sm"
                          className="shrink-0 text-destructive hover:bg-destructive/10 hover:text-destructive"
                          onClick={() => void handleRevokeKey(k.id)}
                        >
                          吊销
                        </Button>
                      </div>
                    ))}
                  </div>
                )}

                <div className="flex items-center gap-2">
                  <Input
                    value={keyName}
                    onChange={(e) => setKeyName(e.target.value)}
                    maxLength={128}
                    disabled={!hasPro}
                    placeholder={hasPro ? '新建 Key，名称便于辨认用途，如：Claude Code' : '开通 Pro 后可创建新 Key'}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                        e.preventDefault();
                        void handleCreateKey();
                      }
                    }}
                  />
                  <Button onClick={() => void handleCreateKey()} disabled={!hasPro || keyBusy}>
                    创建 Key
                  </Button>
                </div>
              </div>
            )}

            {/* 会员与存储 */}
            {tab === 'billing' && (
              <div className="flex flex-col gap-5">
                {billingError && (
                  <div className="rounded-lg border border-destructive/30 bg-destructive/10 px-3 py-2 text-xs text-destructive">
                    {billingError}
                  </div>
                )}

                <div>
                  <div className="mb-2 text-xs font-medium text-muted-foreground">当前方案</div>
                  <div className="rounded-xl border bg-card p-4">
                    <div className="flex items-center justify-between gap-2">
                      <strong className="text-base">{hasPro ? 'CloudTodo Pro 永久买断版' : '免费版'}</strong>
                      <Badge variant={hasPro ? 'success' : 'secondary'}>
                        {hasPro ? 'Pro 永久有效' : entitlement?.deployMode === 'self-hosted' ? '自部署未激活' : '免费版'}
                      </Badge>
                    </div>
                    <div className="mt-1.5 text-xs text-muted-foreground">
                      {entitlement
                        ? [
                            hasPro && entitlement.proActivatedAt ? `激活于 ${fmtLocalDate(entitlement.proActivatedAt)}` : null,
                            entitlement.cloudActive && entitlement.cloudExpireAt
                              ? `官方云扩容有效至 ${fmtLocalDate(entitlement.cloudExpireAt)}`
                              : '云存储按系统基础配额生效',
                          ]
                            .filter(Boolean)
                            .join(' · ')
                        : '正在获取权益状态…'}
                    </div>
                    {!entitlement && <div className="mt-1 text-xs text-muted-foreground">加载中…</div>}
                  </div>
                </div>

                <div>
                  <div className="mb-2 text-xs font-medium text-muted-foreground">云附件存储</div>
                  <div className="rounded-xl border bg-card p-4">
                    {entitlement ? (
                      entitlement.storageQuotaEnforced ? (
                        <>
                          <div className="mb-2 flex items-center justify-between text-sm">
                            <span className="tabular-nums">
                              {fmtQuotaBytes(entitlement.storageUsedBytes)} / {fmtQuotaBytes(entitlement.storageQuotaBytes)}
                            </span>
                            <span className="text-xs text-muted-foreground">
                              {entitlement.storageQuotaBytes > 0
                                ? Math.min(100, Math.round((entitlement.storageUsedBytes / entitlement.storageQuotaBytes) * 100))
                                : 0}
                              %
                            </span>
                          </div>
                          <Progress
                            value={
                              entitlement.storageQuotaBytes > 0
                                ? Math.min(100, (entitlement.storageUsedBytes / entitlement.storageQuotaBytes) * 100)
                                : 0
                            }
                            indicatorClassName={entitlement.storageExceeded ? 'bg-destructive' : undefined}
                          />
                          {entitlement.storageExceeded && (
                            <div className="mt-2 rounded-md bg-destructive/10 px-2.5 py-2 text-[11px] text-destructive">
                              已超过当前存储配额，仅禁止新上传附件；既有附件仍可正常浏览、下载与删除。
                            </div>
                          )}
                        </>
                      ) : (
                        <>
                          <div className="flex items-center justify-between text-sm">
                            <span className="tabular-nums">{fmtQuotaBytes(entitlement.storageUsedBytes)} / 不限（自部署模式）</span>
                            <span className="text-xs text-muted-foreground">无限制</span>
                          </div>
                          <Progress value={0} className="mt-2" />
                        </>
                      )
                    ) : (
                      <div className="text-xs text-muted-foreground">加载中…</div>
                    )}
                  </div>
                </div>

                <div>
                  <div className="mb-2 text-xs font-medium text-muted-foreground">兑换码核销</div>
                  <div className="flex items-center gap-2">
                    <Input
                      value={redeemCode}
                      onChange={(e) => setRedeemCode(e.target.value)}
                      maxLength={64}
                      placeholder="输入兑换码，如 CTD-R-XXXX-XXXX"
                      onKeyDown={(e) => {
                        if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                          e.preventDefault();
                          void handleRedeem();
                        }
                      }}
                    />
                    <Button onClick={() => void handleRedeem()} disabled={redeemBusy}>
                      立即兑换
                    </Button>
                  </div>
                  <p className="mt-1.5 text-[11px] text-muted-foreground">微信付款用户购买兑换码后在此一键核销，权益立即生效。</p>
                </div>

                <div>
                  <div className="mb-2 text-xs font-medium text-muted-foreground">购买方案</div>
                  {products.length === 0 ? (
                    <div className="rounded-lg border border-dashed px-3 py-5 text-center text-xs text-muted-foreground">暂无在售方案</div>
                  ) : (
                    <div className="flex flex-col gap-2">
                      {products.map((p) => (
                        <div key={p.id} className="flex flex-wrap items-center gap-3 rounded-xl border bg-card px-3 py-2.5">
                          <div className="min-w-0 flex-1">
                            <div className="flex flex-wrap items-center gap-1.5 text-sm font-medium">
                              {p.name}
                              <Badge variant="outline">
                                {p.productType === 'LICENSE' ? '永久买断' : `${p.durationDays || 365} 天扩容`}
                              </Badge>
                            </div>
                            {p.description && <div className="mt-0.5 text-[11px] text-muted-foreground">{p.description}</div>}
                          </div>
                          <div className="flex items-center gap-2">
                            <strong className="text-sm tabular-nums">{fmtPriceYuan(p.priceCents)}</strong>
                            <Button
                              size="sm"
                              disabled={!entitlement?.vibepayEnabled || buyingId === p.id}
                              onClick={() => void handleBuy(p.id)}
                            >
                              {entitlement?.vibepayEnabled ? 'VibePay 购买' : '支付维护中'}
                            </Button>
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>

                <div>
                  <div className="mb-2 text-xs font-medium text-muted-foreground">我的自部署 License</div>
                  {!entitlement || (entitlement.licenses || []).length === 0 ? (
                    <div className="rounded-lg border border-dashed px-3 py-5 text-center text-xs text-muted-foreground">
                      开通 Pro 永久买断版后，此处将展示您的自部署 License Key。
                    </div>
                  ) : (
                    <div className="flex flex-col gap-1.5">
                      {(entitlement.licenses || []).map((l: LicenseInfo) => (
                        <div key={l.id} className="flex items-center gap-3 rounded-lg border bg-card px-3 py-2">
                          <div className="min-w-0 flex-1">
                            <code className="block truncate font-mono text-xs">{l.licenseKey}</code>
                            <div className="mt-0.5 text-[11px] text-muted-foreground">
                              {l.licenseStatus === 'ACTIVE' ? '有效' : '已吊销'}
                              {l.boundInstanceId ? ` · 已绑定 ${l.boundInstanceId}` : ' · 未绑定实例'}
                            </div>
                          </div>
                          <Button variant="outline" size="sm" className="shrink-0 gap-1.5" onClick={() => void copyText(l.licenseKey)}>
                            <Copy className="h-3.5 w-3.5" />
                            复制
                          </Button>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              </div>
            )}

            {/* 关于 */}
            {tab === 'about' && (
              <div className="flex flex-col gap-4">
                <div className="flex items-center gap-3">
                  <span className="text-4xl leading-none">🍁</span>
                  <div>
                    <strong className="block text-base">枫哥待办</strong>
                    <span className="text-xs text-muted-foreground">CloudTodo Web</span>
                  </div>
                </div>
                <div className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                  <span>跨平台待办 · 开源自托管 · 内置 MCP 接口</span>
                  <StorageBadge />
                </div>
                <p className="text-sm leading-relaxed text-muted-foreground">
                  React + TypeScript + Vite + Tailwind + shadcn/ui 全面重构，覆盖智能添加、计划分组、日历、搜索、批量处理、专注与习惯、提醒设置与会员存储模块。
                </p>
                <ul className="list-disc space-y-1.5 pl-5 text-sm text-muted-foreground">
                  <li>Web、Android 多端云同步，支持离线记录与冲突处理</li>
                  <li>月、周、日与议程日历，支持拖拽改期</li>
                  <li>自定义清单、标签、步骤、附件与重复任务</li>
                  <li>番茄钟与习惯打卡，近 7 天专注统计</li>
                </ul>
                <div className="text-[11px] text-muted-foreground/80">
                  附件存储：本地磁盘 / MinIO 对象存储 · 存储用量：{fmtSize(entitlement?.storageUsedBytes || 0)}
                </div>
              </div>
            )}
          </div>
        </div>
      </DialogContent>
    </Dialog>
  );
}
