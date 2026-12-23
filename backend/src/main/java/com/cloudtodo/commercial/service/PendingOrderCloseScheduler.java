package com.cloudtodo.commercial.service;

import com.cloudtodo.commercial.config.CommercialProperties;
import com.cloudtodo.commercial.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 待支付订单超时关闭任务：把超时的 PENDING 订单置为 CLOSED，
 * 避免长期占用订单号、污染对账数据与看板统计。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PendingOrderCloseScheduler {

    private final OrderRepository orderRepository;
    private final CommercialProperties properties;

    @Scheduled(
            fixedDelayString = "${cloudtodo.commercial.pending-order-close-interval-ms:600000}",
            initialDelayString = "${cloudtodo.commercial.pending-order-close-initial-delay-ms:60000}")
    @Transactional
    public void closeExpiredPendingOrders() {
        long expireMinutes = properties.getCommercial().getPendingOrderExpireMinutes();
        if (expireMinutes <= 0) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int closed = orderRepository.closePendingOrdersBefore(now.minusMinutes(expireMinutes), now);
        if (closed > 0) {
            log.info("待支付订单超时关闭完成 count={} expireMinutes={}", closed, expireMinutes);
        }
    }
}
