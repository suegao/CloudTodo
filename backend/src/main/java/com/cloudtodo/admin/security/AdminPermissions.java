package com.cloudtodo.admin.security;

import com.cloudtodo.admin.entity.AdminRole;

/**
 * 管理后台方法级权限常量与角色边界说明。
 *
 * <p>角色边界（最小权限）：
 * <ul>
 *   <li>SUPER_ADMIN：全部操作，含资金类动作（退款、补单、标记已付、调权）与商品/兑换码/授权码写操作；</li>
 *   <li>OPS：只读 + 低频运营动作（启停用户、解绑 License、作废兑换码），不能动钱、不能发权益。</li>
 * </ul>
 * 控制器上用 {@code @PreAuthorize(AdminPermissions.SUPER_ADMIN_ONLY)} 收口。
 */
public final class AdminPermissions {

    /** 超级管理员 authority（与 {@link AdminJwtAuthFilter#ROLE_PREFIX} + {@link AdminRole#SUPER_ADMIN} 对齐） */
    public static final String ROLE_SUPER_ADMIN = AdminJwtAuthFilter.ROLE_PREFIX + "SUPER_ADMIN";

    /** 运维 authority（与 {@link AdminJwtAuthFilter#ROLE_PREFIX} + {@link AdminRole#OPS} 对齐） */
    public static final String ROLE_OPS = AdminJwtAuthFilter.ROLE_PREFIX + "OPS";

    /** 资金/发权类动作仅超级管理员可执行 */
    public static final String SUPER_ADMIN_ONLY = "hasAuthority('" + ROLE_SUPER_ADMIN + "')";

    /** 任意后台角色均可执行 */
    public static final String ANY_ADMIN = "hasAnyAuthority('" + ROLE_SUPER_ADMIN + "', '" + ROLE_OPS + "')";

    private AdminPermissions() {
    }
}
