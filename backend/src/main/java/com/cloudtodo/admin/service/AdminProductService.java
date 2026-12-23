package com.cloudtodo.admin.service;

import com.cloudtodo.admin.dto.AdminCommercialDtos.SaveProductRequest;
import com.cloudtodo.audit.AuditService;
import com.cloudtodo.commercial.dto.ProductDto;
import com.cloudtodo.commercial.entity.Product;
import com.cloudtodo.commercial.repository.ProductRepository;
import com.cloudtodo.commercial.service.OrderService;
import com.cloudtodo.exception.ConflictException;
import com.cloudtodo.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/** 管理后台商品 SKU 管理服务（Controller 不直接访问 Repository）。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminProductService {

    private final ProductRepository productRepository;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public List<ProductDto> list() {
        return productRepository.findByDeletedFalseOrderByCreateTimeAsc().stream()
                .map(OrderService::toProductDto)
                .toList();
    }

    @Transactional
    public ProductDto create(SaveProductRequest req) {
        String code = req.code().trim().toUpperCase(Locale.ROOT);
        if (productRepository.existsByCodeAndDeletedFalse(code)) {
            throw new ConflictException("商品编码已存在: " + code);
        }
        Product product = productRepository.save(Product.builder()
                .code(code)
                .name(req.name().trim())
                .description(req.description())
                .productType(req.productType())
                .priceCents(req.priceCents())
                .durationDays(req.durationDays())
                .storageQuotaBytes(req.storageQuotaBytes())
                .enabled(req.enabled() == null || req.enabled())
                .build());
        auditService.record("PRODUCT_CREATE", "PRODUCT", product.getId(),
                "code=" + product.getCode() + ", name=" + product.getName()
                        + ", priceCents=" + product.getPriceCents());
        log.info("管理员创建商品 code={} name={}", product.getCode(), product.getName());
        return OrderService.toProductDto(product);
    }

    @Transactional
    public ProductDto update(String id, SaveProductRequest req) {
        Product product = productRepository.findByExternalIdAndDeletedFalse(id)
                .orElseThrow(() -> new NotFoundException("商品不存在: " + id));
        String code = req.code().trim().toUpperCase(Locale.ROOT);
        if (!code.equals(product.getCode()) && productRepository.existsByCodeAndDeletedFalse(code)) {
            throw new ConflictException("商品编码已存在: " + code);
        }
        String before = "code=" + product.getCode() + ", priceCents=" + product.getPriceCents()
                + ", enabled=" + product.getEnabled();
        product.setCode(code);
        product.setName(req.name().trim());
        product.setDescription(req.description());
        product.setProductType(req.productType());
        product.setPriceCents(req.priceCents());
        product.setDurationDays(req.durationDays());
        product.setStorageQuotaBytes(req.storageQuotaBytes());
        if (req.enabled() != null) {
            product.setEnabled(req.enabled());
        }
        product = productRepository.save(product);
        auditService.record("PRODUCT_UPDATE", "PRODUCT", product.getId(),
                "before[" + before + "] after[code=" + product.getCode() + ", priceCents=" + product.getPriceCents()
                        + ", enabled=" + product.getEnabled() + "]");
        log.info("管理员更新商品 id={} code={}", product.getId(), product.getCode());
        return OrderService.toProductDto(product);
    }
}
