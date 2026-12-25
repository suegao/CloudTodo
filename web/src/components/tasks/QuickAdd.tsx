import { useMemo, useRef, useState } from 'react';
import {
  Calendar,
  Clock,
  Folder,
  Hash,
  Plus,
  Repeat,
  SlidersHorizontal,
  Sparkles,
  Star,
  Sun,
  X,
  type LucideIcon,
} from 'lucide-react';
import { toast } from 'sonner';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { cn } from '@/lib/utils';
import {
  parseSmartText,
  reconcileCancelled,
  TOKEN_ICON_LABELS,
  tokenKey,
  type ParsedToken,
  type TokenType,
} from '@/lib/quick-parse';
import { useAppStore } from '@/store/useAppStore';

const TOKEN_ICONS: Record<TokenType, LucideIcon> = {
  date: Calendar,
  time: Clock,
  tag: Hash,
  list: Folder,
  star: Star,
  repeat: Repeat,
  myday: Sun,
};

interface Draft {
  raw: string;
  cancelled: Set<string>;
}

/**
 * 快速添加：输入即实时解析，Chip 可点击取消单个识别项（原文保留在标题中）；
 * 回车创建任务，「详细」按钮把解析结果带入完整创建弹窗。
 */
export function QuickAdd() {
  const createTaskSmart = useAppStore((s) => s.createTaskSmart);
  const openQuickDetail = useAppStore((s) => s.openQuickDetail);
  const openCreateModal = useAppStore((s) => s.openCreateModal);

  const [raw, setRaw] = useState('');
  const [draft, setDraft] = useState<Draft | null>(null);
  const [busy, setBusy] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);

  const parsed = useMemo(() => parseSmartText(raw, draft && draft.raw === raw ? draft.cancelled : new Set()), [raw, draft]);

  function handleChange(value: string) {
    const cancelled = draft ? reconcileCancelled(draft, value) : new Set<string>();
    setRaw(value);
    setDraft({ raw: value, cancelled });
  }

  function cancelToken(token: ParsedToken) {
    const current = draft && draft.raw === raw ? draft : { raw, cancelled: new Set<string>() };
    const next = new Set(current.cancelled);
    const key = tokenKey(token);
    if (next.has(key)) next.delete(key);
    else next.add(key);
    setDraft({ raw, cancelled: next });
    inputRef.current?.focus();
  }

  function reset() {
    setRaw('');
    setDraft(null);
  }

  async function submit() {
    if (!raw.trim() || busy) return;
    const cancelled = new Set(draft && draft.raw === raw ? draft.cancelled : []);
    const local = parseSmartText(raw, cancelled);
    if (!local.title) {
      toast.error('识别后没有任务标题，请补充内容或取消部分识别');
      return;
    }
    setBusy(true);
    try {
      const created = await createTaskSmart(raw, cancelled);
      if (created) reset();
    } finally {
      setBusy(false);
    }
  }

  async function handleDetail() {
    if (busy) return;
    if (!raw.trim()) {
      openCreateModal();
      return;
    }
    const cancelled = new Set(draft && draft.raw === raw ? draft.cancelled : []);
    setBusy(true);
    try {
      await openQuickDetail(raw, cancelled);
      reset();
    } finally {
      setBusy(false);
    }
  }

  const showPreview = raw.trim().length > 0 && parsed.tokens.length > 0;

  return (
    <div className="px-5 pt-4 sm:px-7">
      <div className="flex items-center gap-2 rounded-xl border bg-card px-3 py-1.5 shadow-sm transition focus-within:border-primary/60 focus-within:ring-2 focus-within:ring-primary/15">
        <Plus className="h-4 w-4 shrink-0 text-primary" />
        <Input
          ref={inputRef}
          value={raw}
          onChange={(e) => handleChange(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
              e.preventDefault();
              void submit();
            }
          }}
          placeholder="添加任务，支持：明天下午3点开会 #标签 @清单 ! 每周三"
          aria-label="智能添加任务"
          className="h-8 border-0 bg-transparent px-0 text-sm shadow-none focus-visible:ring-0"
          disabled={busy}
        />
        <Button
          variant="ghost"
          size="sm"
          className="h-7 shrink-0 gap-1 px-2 text-xs text-muted-foreground"
          onClick={() => void handleDetail()}
          title="带参数详细创建"
          disabled={busy}
        >
          <SlidersHorizontal className="h-3.5 w-3.5" />
          详细
        </Button>
      </div>

      {showPreview && (
        <div
          className="mt-2 flex flex-wrap items-center gap-1.5 rounded-lg border border-dashed bg-muted/40 px-2.5 py-1.5 text-xs animate-fade-in"
          aria-live="polite"
        >
          <span className="inline-flex items-center gap-1 text-muted-foreground">
            <Sparkles className="h-3.5 w-3.5" />
            已识别
          </span>
          {parsed.tokens.map((token) => {
            const Icon = TOKEN_ICONS[token.type] || Sparkles;
            return (
              <button
                key={tokenKey(token)}
                type="button"
                onClick={() => cancelToken(token)}
                title={`取消${TOKEN_ICON_LABELS[token.type]?.name || '语法'}识别，恢复原文`}
                className={cn(
                  'inline-flex items-center gap-1 rounded-full border bg-background px-2 py-0.5 text-[11px] font-medium transition hover:border-destructive/50 hover:text-destructive',
                )}
              >
                <Icon className="h-3 w-3" />
                {TOKEN_ICON_LABELS[token.type]?.name || '语法'} · {token.label || token.raw}
                <X className="h-3 w-3 opacity-60" />
              </button>
            );
          })}
          <span className="ml-1 text-[11px] text-muted-foreground">
            任务标题：<strong className="text-foreground">{parsed.title || '（仅包含语法，请输入标题）'}</strong>
            {' '}· 点击 Chip 可取消识别，回车创建
          </span>
        </div>
      )}
    </div>
  );
}

/** 复用：任务行 Chip 生成（供 TaskItem / 日历等使用） */
export const tokenName = TOKEN_ICON_LABELS;
