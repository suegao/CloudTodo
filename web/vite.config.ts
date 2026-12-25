import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import path from 'node:path';

/**
 * 托管方案 A：
 * - 开发期 `npm run dev`：Vite 优先，`/api`、`/mcp` 代理到 Spring Boot（默认 8080，可用 VITE_API_PROXY_TARGET 覆盖）。
 * - `npm run build`：产物直接写回 `backend/src/main/resources/static`，保证单 Jar 一键启动。
 * - `npm run build:standalone`：产物输出到 `web/dist`，供 Nginx 独立托管（`/api` 反代到后端）。
 * 不使用 History 子路径路由，避免与 `/api/**`、`/mcp/**`、`/h2-console/**`、`/swagger-ui/**` 冲突。
 */
const backendTarget = process.env.VITE_API_PROXY_TARGET || 'http://127.0.0.1:8080';

export default defineConfig(({ mode }) => {
  const standalone = mode === 'standalone';
  return {
    plugins: [react()],
    resolve: {
      alias: {
        '@': path.resolve(__dirname, './src'),
      },
    },
    server: {
      port: 5173,
      proxy: {
        '/api': { target: backendTarget, changeOrigin: true },
        '/mcp': { target: backendTarget, changeOrigin: true },
        '/swagger-ui': { target: backendTarget, changeOrigin: true },
        '/v3/api-docs': { target: backendTarget, changeOrigin: true },
      },
    },
    build: {
      // 默认写回 Spring Boot 静态目录；standalone 模式输出到 web/dist
      outDir: standalone ? path.resolve(__dirname, './dist') : path.resolve(__dirname, '../backend/src/main/resources/static'),
      emptyOutDir: true,
      sourcemap: false,
      target: 'es2020',
      rollupOptions: {
        output: {
          manualChunks: {
            react: ['react', 'react-dom'],
            editor: ['lucide-react', 'sonner', 'zustand'],
          },
        },
      },
    },
  };
});
