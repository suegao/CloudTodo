package com.cloudtodo.commercial.service;

import com.cloudtodo.commercial.Feature;
import com.cloudtodo.commercial.dto.EntitlementDto;
import com.cloudtodo.commercial.entity.UserEntitlement;

/** 权益判定抽象接口：业务代码只依赖本接口，不直接读写订单或会员字段。 */
public interface EntitlementService {

    /** 判断用户是否拥有指定功能权限 */
    boolean hasFeature(String userId, Feature feature);

    /** 校验功能权限，未开通时抛出 HTTP 403 + PRO_REQUIRED */
    void requireFeature(String userId, Feature feature);

    /** 获取用户当前生效的附件总配额（字节）；不限配额时返回 Long.MAX_VALUE */
    long getStorageQuotaBytes(String userId);

    /** 当前部署模式是否强制执行云存储配额 */
    boolean isStorageQuotaEnforced();

    /** 校验本次上传是否超配额；超限抛 HTTP 403 + STORAGE_QUOTA_EXCEEDED */
    void checkStorageQuota(String userId, long additionalBytes);

    /** 新用户注册时同一事务初始化默认免费权益记录 */
    UserEntitlement initDefaultEntitlement(String userId);

    /** 获取用户完整权益快照、存储用量与 License 列表 */
    EntitlementDto getMyEntitlement(String userId);
}
