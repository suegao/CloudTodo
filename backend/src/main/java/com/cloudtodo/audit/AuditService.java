package com.cloudtodo.audit;

import com.cloudtodo.admin.entity.AdminUser;
import com.cloudtodo.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 敏感操作审计写入。审计失败不得影响主流程（独立事务 + 吞掉异常并记错误日志）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private static final int MAX_DETAIL_LENGTH = 1024;

    private final AuditLogRepository auditLogRepository;

    /**
     * 记录一条审计流水；操作者从当前安全上下文推断（管理员 > 登录用户 > SYSTEM）。
     * 使用默认传播级别加入调用方事务：审计与业务同生共死（动作成功才留痕），
     * 同时避免 REQUIRES_NEW 额外占用连接池导致高并发下连接耗尽。
     */
    @Transactional
    public void record(String action, String targetType, String targetId, String detail) {
        try {
            AuditLog.AuditLogBuilder builder = AuditLog.builder()
                    .action(action)
                    .targetType(targetType)
                    .targetId(targetId)
                    .detail(truncate(detail))
                    .actorType("SYSTEM");
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof AdminUser admin) {
                builder.actorType("ADMIN")
                        .actorId(admin.getId())
                        .actorName(admin.getUsername());
            } else if (auth != null && auth.getPrincipal() instanceof User user) {
                builder.actorType("USER")
                        .actorId(user.getId())
                        .actorName(user.getEmail());
            }
            auditLogRepository.save(builder.build());
        } catch (Exception e) {
            // 审计落库失败不能回滚业务（业务已提交/进行中），但必须留错误日志便于排查
            log.error("写入操作审计失败 action={} targetType={} targetId={}", action, targetType, targetId, e);
        }
    }

    private static String truncate(String detail) {
        if (!StringUtils.hasText(detail)) {
            return null;
        }
        return detail.length() > MAX_DETAIL_LENGTH ? detail.substring(0, MAX_DETAIL_LENGTH) : detail;
    }
}
