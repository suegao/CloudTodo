import { useEffect } from 'react';
import { Toaster } from 'sonner';
import { TooltipProvider } from '@/components/ui/tooltip';
import { LandingPage } from '@/components/landing/LandingPage';
import { AuthPage } from '@/components/auth/AuthPage';
import { Workspace } from '@/components/layout/Workspace';
import { useAppStore, type ThemeMode } from '@/store/useAppStore';

function effectiveDark(mode: ThemeMode): boolean {
  if (mode === 'auto') {
    return typeof window !== 'undefined' && !!window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
  }
  return mode === 'dark';
}

/** 顶层：主题初始化 + Landing / Auth / Workspace 切换 */
export function App() {
  const user = useAppStore((s) => s.user);
  const booting = useAppStore((s) => s.booting);
  const authScreen = useAppStore((s) => s.authScreen);
  const themeMode = useAppStore((s) => s.prefs.themeMode);
  const fontSize = useAppStore((s) => s.prefs.fontSize);

  // 应用启动：恢复登录态并首次全量同步
  useEffect(() => {
    void useAppStore.getState().boot();
  }, []);

  // 主题与字号同步到 <html data-theme data-font-size>（沿用既有 CSS 约定）
  useEffect(() => {
    const apply = () => {
      document.documentElement.setAttribute('data-theme', effectiveDark(themeMode) ? 'dark' : 'light');
      document.documentElement.setAttribute('data-font-size', fontSize);
      document.documentElement.style.colorScheme = effectiveDark(themeMode) ? 'dark' : 'light';
    };
    apply();
    if (themeMode !== 'auto' || !window.matchMedia) return;
    const media = window.matchMedia('(prefers-color-scheme: dark)');
    const onChange = () => apply();
    media.addEventListener('change', onChange);
    return () => media.removeEventListener('change', onChange);
  }, [themeMode, fontSize]);

  // 401 等全局错误统一由 sonner 展示
  useEffect(() => {
    const onUnhandled = (e: PromiseRejectionEvent) => {
      // 仅在控制台记录，不弹重复提示（业务错误已在各操作处 toast）
      console.warn('未处理的异步异常', e.reason);
    };
    window.addEventListener('unhandledrejection', onUnhandled);
    return () => window.removeEventListener('unhandledrejection', onUnhandled);
  }, []);

  return (
    <TooltipProvider delayDuration={300}>
      {booting && !user ? (
        <div className="flex h-screen items-center justify-center bg-background">
          <div className="flex flex-col items-center gap-3 text-muted-foreground">
            <span className="text-4xl">🍁</span>
            <span className="text-sm">正在加载…</span>
          </div>
        </div>
      ) : user ? (
        <Workspace />
      ) : authScreen === 'auth' ? (
        <AuthPage />
      ) : (
        <LandingPage />
      )}

      <Toaster
        position="bottom-center"
        richColors
        closeButton
        toastOptions={{ className: 'text-sm' }}
      />
    </TooltipProvider>
  );
}

export default App;
