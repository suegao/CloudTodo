package com.cloudtodo.commercial.repository;

import com.cloudtodo.commercial.entity.License;
import com.cloudtodo.commercial.entity.LicenseStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface LicenseRepository extends JpaRepository<License, Long> {

    Optional<License> findByExternalIdAndDeletedFalse(String externalId);

    Optional<License> findByLicenseKeyAndDeletedFalse(String licenseKey);

    boolean existsByLicenseKey(String licenseKey);

    List<License> findByUserIdAndDeletedFalseOrderByCreateTimeDesc(String userId);

    List<License> findByOrderIdAndDeletedFalse(String orderId);

    Optional<License> findFirstByOrderIdAndDeletedFalse(String orderId);

    long countByLicenseStatusAndDeletedFalse(LicenseStatus licenseStatus);

    @Query("select l from License l where l.deleted = false "
            + "and (:licenseStatus is null or l.licenseStatus = :licenseStatus) "
            + "and (:keyword is null or lower(l.licenseKey) like :keyword "
            + "     or lower(l.userId) like :keyword "
            + "     or (l.orderId is not null and lower(l.orderId) like :keyword) "
            + "     or (l.boundInstanceId is not null and lower(l.boundInstanceId) like :keyword)) "
            + "order by l.createTime desc")
    Page<License> search(@Param("keyword") String keyword,
                         @Param("licenseStatus") LicenseStatus licenseStatus,
                         Pageable pageable);
}
