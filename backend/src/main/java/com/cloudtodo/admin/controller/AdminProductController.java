package com.cloudtodo.admin.controller;

import com.cloudtodo.admin.dto.AdminCommercialDtos.SaveProductRequest;
import com.cloudtodo.admin.security.AdminPermissions;
import com.cloudtodo.admin.service.AdminProductService;
import com.cloudtodo.commercial.dto.ProductDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 管理后台商品 SKU 管理接口。 */
@RestController
@RequestMapping("/api/admin/products")
@RequiredArgsConstructor
public class AdminProductController {

    private final AdminProductService adminProductService;

    @GetMapping
    public List<ProductDto> list() {
        return adminProductService.list();
    }

    @PostMapping
    @PreAuthorize(AdminPermissions.SUPER_ADMIN_ONLY)
    public ProductDto create(@Valid @RequestBody SaveProductRequest req) {
        return adminProductService.create(req);
    }

    @PutMapping("/{id}")
    @PreAuthorize(AdminPermissions.SUPER_ADMIN_ONLY)
    public ProductDto update(@PathVariable String id, @Valid @RequestBody SaveProductRequest req) {
        return adminProductService.update(id, req);
    }
}
