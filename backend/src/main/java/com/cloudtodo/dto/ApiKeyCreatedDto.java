package com.cloudtodo.dto;

import java.time.Instant;

/** 创建成功响应：完整 key 仅此一次返回，之后无法再次查看 */
public record ApiKeyCreatedDto(String id, String name, String key, String keyPrefix, Instant createdAt) {

    /* 字段说明：id=Key 记录 id；name=用途名称；key=明文 Key（仅本次返回，务必保存）；
       keyPrefix=明文前缀（界面辨认用）；createdAt=创建时间 */
}
