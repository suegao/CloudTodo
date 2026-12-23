package com.cloudtodo.commercial.repository;

import com.cloudtodo.commercial.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    Optional<Product> findByExternalIdAndDeletedFalse(String externalId);

    /** 结算/退款容错：即使 SKU 已软删，历史订单仍需能完成结算与退款 */
    Optional<Product> findByExternalId(String externalId);

    Optional<Product> findByCodeAndDeletedFalse(String code);

    boolean existsByCodeAndDeletedFalse(String code);

    long countByDeletedFalse();

    List<Product> findByDeletedFalseOrderByCreateTimeAsc();

    List<Product> findByEnabledTrueAndDeletedFalseOrderByPriceCentsAsc();

    List<Product> findByExternalIdInAndDeletedFalse(Collection<String> externalIds);
}
