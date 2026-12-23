package com.cloudtodo.commercial;

/** 商业化进阶功能枚举（预留扩展点，业务代码仅经 EntitlementService 判定）。 */
public enum Feature {
    /** API Key 创建权限 */
    API_KEY,
    /** MCP 服务端接入权限 */
    MCP_ACCESS,
    /** 预留：AI 助手能力 */
    AI_ASSISTANT,
    /** 预留：自定义/多云存储配置 */
    CUSTOM_STORAGE
}
