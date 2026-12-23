package com.cloudtodo.admin.controller;

import com.cloudtodo.admin.dto.DashboardOverviewDto;
import com.cloudtodo.admin.service.AdminDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 管理后台概览看板统计接口。 */
@RestController
@RequestMapping("/api/admin/dashboard")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;

    @GetMapping("/overview")
    public DashboardOverviewDto overview() {
        return adminDashboardService.overview();
    }
}
