package com.cloudtodo.entity;

import com.cloudtodo.util.SnowflakeIdGenerator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** 统一实体写入前置处理：雪花主键、外部 UUID、审计名称与默认值。 */
@Component
public class BaseEntityListener {
    private static SnowflakeIdGenerator idGenerator;

    @Autowired
    public BaseEntityListener(SnowflakeIdGenerator idGenerator) {
        BaseEntityListener.idGenerator = idGenerator;
    }

    @jakarta.persistence.PrePersist
    public void prePersist(BaseEntity entity) {
        if (entity.getIdInternal() == null) entity.setInternalId(idGenerator.nextId());
        if (entity.getExternalId() == null) entity.setExternalId(UUID.randomUUID().toString());
        if (entity.getDeleted() == null) entity.setDeleted(false);
        if (entity.getStatus() == null) entity.setStatus(true);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (entity.getCreateTime() == null) entity.setCreateTime(now);
        if (entity.getUpdateTime() == null) entity.setUpdateTime(now);
        if (entity.getCreatedBy() == null) entity.setCreatedBy(BaseEntity.SYSTEM);
        if (entity.getUpdatedBy() == null) entity.setUpdatedBy(BaseEntity.SYSTEM);
        if (entity.getCreatedByName() == null) entity.setCreatedByName(entity.getCreatedBy());
        if (entity.getUpdatedByName() == null) entity.setUpdatedByName(entity.getUpdatedBy());
    }
}
