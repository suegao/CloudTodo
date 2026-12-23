package com.cloudtodo.commercial.repository;

import com.cloudtodo.commercial.entity.RedeemCode;
import com.cloudtodo.commercial.entity.RedeemStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RedeemCodeRepository extends JpaRepository<RedeemCode, Long> {

    Optional<RedeemCode> findByExternalIdAndDeletedFalse(String externalId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RedeemCode r where r.code = :code and r.deleted = false")
    Optional<RedeemCode> findByCodeForUpdate(@Param("code") String code);

    boolean existsByCode(String code);

    long countByRedeemStatusAndDeletedFalse(RedeemStatus redeemStatus);

    @Query("select r from RedeemCode r where r.deleted = false "
            + "and (:batchNo is null or r.batchNo = :batchNo) "
            + "and (:redeemStatus is null or r.redeemStatus = :redeemStatus) "
            + "and (:keyword is null or lower(r.code) like :keyword "
            + "     or lower(r.batchNo) like :keyword "
            + "     or (r.usedByUserId is not null and lower(r.usedByUserId) like :keyword) "
            + "     or (r.remark is not null and lower(r.remark) like :keyword)) "
            + "order by r.createTime desc")
    Page<RedeemCode> search(@Param("batchNo") String batchNo,
                            @Param("redeemStatus") RedeemStatus redeemStatus,
                            @Param("keyword") String keyword,
                            Pageable pageable);
}
