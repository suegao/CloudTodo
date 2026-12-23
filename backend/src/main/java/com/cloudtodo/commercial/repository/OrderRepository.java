package com.cloudtodo.commercial.repository;

import com.cloudtodo.commercial.entity.Order;
import com.cloudtodo.commercial.entity.OrderChannel;
import com.cloudtodo.commercial.entity.PayStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByExternalIdAndDeletedFalse(String externalId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.orderNo = :orderNo and o.deleted = false")
    Optional<Order> findByOrderNoForUpdate(@Param("orderNo") String orderNo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.externalId = :externalId and o.deleted = false")
    Optional<Order> findByExternalIdForUpdate(@Param("externalId") String externalId);

    List<Order> findByUserIdAndDeletedFalseOrderByCreateTimeDesc(String userId);

    /** 复用最近一次待支付订单（下单幂等，避免重复点击堆单） */
    Optional<Order> findFirstByUserIdAndProductIdAndPayStatusAndDeletedFalseOrderByCreateTimeDesc(
            String userId, String productId, PayStatus payStatus);

    /** 超时未支付订单批量关闭（PENDING -> CLOSED） */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Order o set o.payStatus = com.cloudtodo.commercial.entity.PayStatus.CLOSED, o.updateTime = :now "
            + "where o.payStatus = com.cloudtodo.commercial.entity.PayStatus.PENDING "
            + "and o.createTime < :before and o.deleted = false")
    int closePendingOrdersBefore(@Param("before") LocalDateTime before, @Param("now") LocalDateTime now);

    /** 退款后重算云配额：该用户其它仍然有效的已支付云扩容订单 */
    @Query("select o from Order o join Product p on p.externalId = o.productId "
            + "where o.userId = :userId and o.payStatus = com.cloudtodo.commercial.entity.PayStatus.PAID "
            + "and p.productType = com.cloudtodo.commercial.entity.ProductType.CLOUD_SUB "
            + "and o.deleted = false and o.externalId <> :excludeOrderId")
    List<Order> findOtherPaidCloudOrders(@Param("userId") String userId,
                                         @Param("excludeOrderId") String excludeOrderId);

    List<Order> findTop10ByDeletedFalseOrderByCreateTimeDesc();

    long countByPayStatusAndDeletedFalse(PayStatus payStatus);

    @Query("select count(o) from Order o where o.payStatus = :payStatus and o.paidAt >= :since and o.deleted = false")
    long countPaidSince(@Param("payStatus") PayStatus payStatus, @Param("since") LocalDateTime since);

    @Query("select coalesce(sum(o.amountCents), 0) from Order o where o.payStatus = :payStatus and o.deleted = false")
    long sumAmountByPayStatus(@Param("payStatus") PayStatus payStatus);

    @Query("select coalesce(sum(o.amountCents), 0) from Order o "
            + "where o.payStatus = :payStatus and o.paidAt >= :since and o.deleted = false")
    long sumAmountByPayStatusSince(@Param("payStatus") PayStatus payStatus, @Param("since") LocalDateTime since);

    @Query("select count(o) from Order o join Product p on p.externalId = o.productId "
            + "where o.userId = :userId and o.payStatus = com.cloudtodo.commercial.entity.PayStatus.PAID "
            + "and p.productType = com.cloudtodo.commercial.entity.ProductType.LICENSE "
            + "and o.deleted = false and o.externalId <> :excludeOrderId")
    long countOtherPaidLicenseOrders(@Param("userId") String userId, @Param("excludeOrderId") String excludeOrderId);

    @Query("select o from Order o where o.deleted = false "
            + "and (:payStatus is null or o.payStatus = :payStatus) "
            + "and (:channel is null or o.channel = :channel) "
            + "and (:keyword is null or lower(o.orderNo) like :keyword "
            + "     or lower(o.userId) like :keyword "
            + "     or lower(o.productCodeSnapshot) like :keyword "
            + "     or (o.channelTradeNo is not null and lower(o.channelTradeNo) like :keyword)) "
            + "order by o.createTime desc")
    Page<Order> search(@Param("keyword") String keyword,
                       @Param("payStatus") PayStatus payStatus,
                       @Param("channel") OrderChannel channel,
                       Pageable pageable);
}
