package com.cloudtodo.util;

import com.cloudtodo.entity.User;
import com.cloudtodo.exception.UnauthorizedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * 获取当前登录用户（由 JwtAuthFilter 注入 SecurityContext）。
 */
@Component
public class CurrentUserService {

    /** 获取当前登录用户；无认证上下文抛 401 */
    public User get() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof User user)) {
            throw new UnauthorizedException("未登录或登录已过期");
        }
        return user;
    }

    /** 获取当前登录用户 id（get().getId() 快捷方式） */
    public String getId() {
        return get().getId();
    }
}
