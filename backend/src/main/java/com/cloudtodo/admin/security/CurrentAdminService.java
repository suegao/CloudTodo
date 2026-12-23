package com.cloudtodo.admin.security;

import com.cloudtodo.admin.entity.AdminUser;
import com.cloudtodo.exception.UnauthorizedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** 获取当前登录管理员。 */
@Component
public class CurrentAdminService {

    public AdminUser get() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AdminUser admin)) {
            throw new UnauthorizedException("管理员未登录或登录已过期");
        }
        return admin;
    }
}
