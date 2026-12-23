package com.cloudtodo.admin.controller;

import com.cloudtodo.admin.dto.PageResponse;
import com.cloudtodo.admin.security.AdminPermissions;
import com.cloudtodo.commercial.dto.LicenseDto;
import com.cloudtodo.commercial.entity.License;
import com.cloudtodo.commercial.entity.LicenseStatus;
import com.cloudtodo.commercial.service.LicenseService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/** 管理后台 License 授权码管理接口：列表、强制解绑、吊销。 */
@RestController
@RequestMapping("/api/admin/licenses")
@RequiredArgsConstructor
public class AdminLicenseController {

    private final LicenseService licenseService;

    @GetMapping
    public PageResponse<LicenseDto> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) LicenseStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<License> result = licenseService.search(keyword, status, page, size);
        List<LicenseDto> items = result.getContent().stream()
                .map(AdminLicenseController::toDto)
                .toList();
        return new PageResponse<>(items, result.getTotalElements(), result.getNumber(), result.getSize());
    }

    @PostMapping("/{id}/unbind")
    public LicenseDto unbind(@PathVariable String id) {
        return licenseService.unbindInstance(id);
    }

    @PostMapping("/{id}/revoke")
    @PreAuthorize(AdminPermissions.SUPER_ADMIN_ONLY)
    public LicenseDto revoke(@PathVariable String id) {
        return licenseService.revoke(id);
    }

    private static LicenseDto toDto(License l) {
        return new LicenseDto(
                l.getId(),
                l.getLicenseKey(),
                l.getUserId(),
                l.getOrderId(),
                l.getLicenseStatus(),
                l.getBoundInstanceId(),
                toInstant(l.getLastRebindAt()),
                toInstant(l.getCreateTime())
        );
    }

    private static Instant toInstant(LocalDateTime v) {
        return v == null ? null : v.toInstant(ZoneOffset.UTC);
    }
}
