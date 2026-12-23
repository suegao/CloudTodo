package com.cloudtodo.admin.controller;

import com.cloudtodo.admin.dto.AdminUserDtos.AdjustEntitlementRequest;
import com.cloudtodo.admin.dto.AdminUserDtos.AdminUserRow;
import com.cloudtodo.admin.dto.AdminUserDtos.UpdateUserStatusRequest;
import com.cloudtodo.admin.dto.PageResponse;
import com.cloudtodo.admin.security.AdminPermissions;
import com.cloudtodo.admin.service.AdminUserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 管理后台用户与权益调整接口。 */
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminUserService adminUserService;

    @GetMapping
    public PageResponse<AdminUserRow> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) Boolean proOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminUserService.listUsers(keyword, enabled, proOnly, page, size);
    }

    @PutMapping("/{id}/status")
    public AdminUserRow updateStatus(@PathVariable String id,
                                     @Valid @RequestBody UpdateUserStatusRequest req) {
        return adminUserService.updateStatus(id, req.enabled());
    }

    @PutMapping("/{id}/entitlement")
    @PreAuthorize(AdminPermissions.SUPER_ADMIN_ONLY)
    public AdminUserRow adjustEntitlement(@PathVariable String id,
                                          @Valid @RequestBody AdjustEntitlementRequest req) {
        return adminUserService.adjustEntitlement(id, req);
    }
}
