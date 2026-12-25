import { useState, type FormEvent } from 'react';
import { ArrowLeft, Loader2, Lock, Mail, User as UserIcon } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { useAppStore } from '@/store/useAppStore';
import { cn } from '@/lib/utils';

/** 登录 / 注册表单：提交时由 store 走 auth-crypto 信封加密（未启用自动回落明文） */
export function AuthPage() {
  const authMode = useAppStore((s) => s.authMode);
  const setAuthMode = useAppStore((s) => s.setAuthMode);
  const setAuthScreen = useAppStore((s) => s.setAuthScreen);
  const submitAuth = useAppStore((s) => s.submitAuth);
  const submitting = useAppStore((s) => s.authSubmitting);
  const authError = useAppStore((s) => s.authError);

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [localError, setLocalError] = useState('');

  const isRegister = authMode === 'register';
  const errorText = localError || authError || '';

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setLocalError('');
    const trimmedEmail = email.trim();
    if (!trimmedEmail) {
      setLocalError('请输入邮箱');
      return;
    }
    if (password.length < 6) {
      setLocalError('密码至少 6 位');
      return;
    }
    const ok = await submitAuth(trimmedEmail, password, displayName);
    if (ok) {
      setPassword('');
    } else {
      // 失败后清空密码（与旧版一致，错误信息保留在 authError）
      setPassword('');
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-background px-4">
      <div
        className="pointer-events-none fixed inset-0 -z-10"
        style={{
          background: 'radial-gradient(55% 45% at 50% 0%, hsl(var(--primary) / 0.13), transparent 70%)',
        }}
      />
      <div className="w-full max-w-sm">
        <button
          type="button"
          onClick={() => setAuthScreen('landing')}
          className="mb-4 inline-flex items-center gap-1 text-sm text-muted-foreground transition hover:text-foreground"
        >
          <ArrowLeft className="h-4 w-4" />
          返回首页
        </button>

        <div className="rounded-2xl border bg-card p-6 shadow-xl sm:p-8">
          <div className="mb-6 flex flex-col items-center gap-1 text-center">
            <span className="text-4xl leading-none">🍁</span>
            <h1 className="mt-2 text-xl font-semibold">枫哥待办</h1>
            <p className="text-sm text-muted-foreground">跨设备云同步待办 · Web &amp; Android</p>
          </div>

          <div className="mb-5 grid grid-cols-2 rounded-lg bg-muted p-1 text-sm">
            {(['login', 'register'] as const).map((mode) => (
              <button
                key={mode}
                type="button"
                onClick={() => {
                  setAuthMode(mode);
                  setLocalError('');
                }}
                className={cn(
                  'rounded-md py-1.5 font-medium transition',
                  authMode === mode ? 'bg-background text-foreground shadow-sm' : 'text-muted-foreground hover:text-foreground',
                )}
              >
                {mode === 'login' ? '登录' : '注册'}
              </button>
            ))}
          </div>

          <form onSubmit={handleSubmit} className="flex flex-col gap-4" noValidate>
            {isRegister && (
              <div className="grid gap-1.5">
                <Label htmlFor="auth-displayname">昵称</Label>
                <div className="relative">
                  <UserIcon className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                  <Input
                    id="auth-displayname"
                    placeholder="你的昵称"
                    maxLength={64}
                    value={displayName}
                    onChange={(e) => setDisplayName(e.target.value)}
                    className="pl-9"
                    autoComplete="nickname"
                  />
                </div>
              </div>
            )}
            <div className="grid gap-1.5">
              <Label htmlFor="auth-email">邮箱</Label>
              <div className="relative">
                <Mail className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                <Input
                  id="auth-email"
                  type="email"
                  placeholder="you@example.com"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  className="pl-9"
                  autoComplete="email"
                  required
                />
              </div>
            </div>
            <div className="grid gap-1.5">
              <Label htmlFor="auth-password">密码</Label>
              <div className="relative">
                <Lock className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                <Input
                  id="auth-password"
                  type="password"
                  placeholder="至少 6 位"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  className="pl-9"
                  autoComplete={isRegister ? 'new-password' : 'current-password'}
                  minLength={6}
                  required
                />
              </div>
            </div>

            {errorText && (
              <div
                role="alert"
                className="rounded-md border border-destructive/30 bg-destructive/10 px-3 py-2 text-sm text-destructive"
              >
                {errorText}
              </div>
            )}

            <Button type="submit" size="lg" className="mt-1 w-full" disabled={submitting}>
              {submitting && <Loader2 className="h-4 w-4 animate-spin" />}
              {isRegister ? '注 册' : '登 录'}
            </Button>
          </form>

          <p className="mt-5 text-center text-xs text-muted-foreground">
            数据通过账号在多端同步 · 支持附件上传（本地/MinIO 存储）
          </p>
        </div>
      </div>
    </div>
  );
}
