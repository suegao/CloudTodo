package com.cloudtodo.commercial.config;

import com.cloudtodo.commercial.entity.Product;
import com.cloudtodo.commercial.entity.ProductType;
import com.cloudtodo.commercial.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 仅在 Flyway 关闭（如单元测试 create-drop 模式）时补齐初始 SKU 种子数据。
 * 生产与 Flyway 模式统一由 V3 迁移脚本写入。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "spring.flyway.enabled", havingValue = "false")
@RequiredArgsConstructor
public class FallbackProductSeedRunner implements ApplicationRunner {

    public static final String SKU_LIFETIME_PRO = "LIFETIME_PRO";
    public static final String SKU_CLOUD_1Y_5G = "CLOUD_1Y_5G";
    private static final long FIVE_GB_BYTES = 5L * 1024 * 1024 * 1024;

    private final ProductRepository productRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!productRepository.existsByCodeAndDeletedFalse(SKU_LIFETIME_PRO)) {
            productRepository.save(Product.builder()
                    .externalId("00000000-0000-4000-8000-000000000001")
                    .code(SKU_LIFETIME_PRO)
                    .name("CloudTodo Pro 永久买断版")
                    .description("永久解锁 MCP 接入、API Key 管理，附带 1 个永久自部署 License 授权码。")
                    .productType(ProductType.LICENSE)
                    .priceCents(9900L)
                    .durationDays(null)
                    .storageQuotaBytes(null)
                    .enabled(true)
                    .build());
        }
        if (!productRepository.existsByCodeAndDeletedFalse(SKU_CLOUD_1Y_5G)) {
            productRepository.save(Product.builder()
                    .externalId("00000000-0000-4000-8000-000000000002")
                    .code(SKU_CLOUD_1Y_5G)
                    .name("官方云存储扩容 5GB（1 年）")
                    .description("将官方云附件存储总额度扩容至 5GB，有效期 365 天，支持重复叠加延期。")
                    .productType(ProductType.CLOUD_SUB)
                    .priceCents(4900L)
                    .durationDays(365)
                    .storageQuotaBytes(FIVE_GB_BYTES)
                    .enabled(true)
                    .build());
        }
        log.debug("Flyway 已关闭，初始 SKU 种子检查完成");
    }
}
