# 管理后台（admin-web）构建与部署

CloudTodo 管理后台是独立 SPA（Vue 3 + Vite + Element Plus），与 C 端 Web 共用同一套后端接口，
但使用**独立鉴权体系**（独立密钥、独立安全过滤链、独立 CORS 白名单）。

## 1. 本地开发

```bash
cd admin-web
npm install
npm run dev          # http://localhost:5174，/api 代理到 http://localhost:12313
```

后端同时启动（默认端口 12313）：

```bash
cd backend
export CLOUDTODO_ADMIN_JWT_SECRET='local-dev-secret-key-at-least-32-bytes-long'
export ADMIN_INIT_USERNAME=admin
export ADMIN_INIT_PASSWORD='Admin@12345'
mvn spring-boot:run
```

首次启动若 `admin_users` 为空会创建超管：

- 配了 `ADMIN_INIT_PASSWORD` → 直接用该密码；
- 未配 → 随机生成：dev profile 打印在启动日志，其它环境写入 `./data/admin-init-password.txt`（首次登录后请删除）。

## 2. 生产构建

```bash
cd admin-web
npm ci
npm run build        # 产物在 dist/
```

`dist/` 是纯静态文件，用 Nginx 等托管并反代 `/api` 到后端即可（同域部署，Cookie 才能正常携带）：

```nginx
server {
    listen 443 ssl;
    server_name admin.example.com;

    root /var/www/cloudtodo-admin;
    index index.html;
    try_files $uri $uri/ /index.html;      # history 路由

    location /api/ {
        proxy_pass http://127.0.0.1:12313;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    add_header X-Content-Type-Options nosniff always;
    add_header Referrer-Policy no-referrer always;
    add_header X-Frame-Options DENY always;
}
```

## 3. 必配环境变量

| 变量 | 说明 |
|---|---|
| `CLOUDTODO_ADMIN_JWT_SECRET` | **必填**，≥32 字节随机串；留空、过短或仍是示例值会**启动失败** |
| `CLOUDTODO_ADMIN_JWT_EXPIRE_HOURS` | 会话有效期，默认 24 小时 |
| `CLOUDTODO_ADMIN_COOKIE_SECURE` | HTTPS 部署请设 `true` |
| `CLOUDTODO_ADMIN_CORS_ALLOWED_ORIGINS` | 管理后台来源白名单（默认仅 `http://localhost:5174`）；前后端同域反代时可留默认 |
| `ADMIN_INIT_USERNAME` / `ADMIN_INIT_PASSWORD` | 首个超管凭据（仅 `admin_users` 为空时生效） |
| `ADMIN_INIT_PASSWORD_FILE` | 随机初始密码落盘路径，默认 `./data/admin-init-password.txt` |

## 4. 会话与安全说明

- 登录成功后服务端下发 **HttpOnly + SameSite=Strict** Cookie（`path=/api/admin`），前端不存储 JWT，
  避免 XSS 直接窃取后台令牌；`Authorization: Bearer` 仍保留给脚本与联调使用。
- Cookie + 无 CSRF Token 的组合依赖 `SameSite=Strict` 阻断跨站携带；前后端必须同域（或至少同 site）部署。
- 登录接口复用 C 端限流器（IP + 账号窗口限流 + 失败递增延迟），防暴力破解。
- 管理后台接口走独立 CORS 白名单（`/api/admin/**`），不受 C 端 `*` 放开策略影响。
- 敏感操作（退款、补单、标记已付、调权、封禁、商品变更、License 解绑/吊销、兑换码生成/核销/作废）
  写入 `admin_audit_logs`，记录操作者、动作、目标与详情，便于对账追责。

## 5. 功能菜单（按部署模式）

| 菜单 | saas | self-hosted |
|---|---|---|
| 概览看板 | ✅ | ✅ |
| 用户管理（封禁 / 调权） | ✅ | ✅ |
| 订单管理（补单 / 标记已付 / 退款） | ✅ | — |
| 商品与兑换码 | ✅ | — |
| License 授权 | ✅ | ✅（实例激活） |
