package com.cloudtodo.dto;

import com.cloudtodo.entity.Priority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 任务批量操作请求。服务端只处理属于当前用户且未删除的任务。
 */
public record TaskBatchRequest(
        @NotEmpty(message = "任务 id 列表不能为空")
        List<@NotBlank(message = "任务 id 不能为空") String> ids,
        @NotNull(message = "批量操作类型不能为空")
        BatchAction action,
        /** MOVE 时使用；null 表示移到未归类 */
        String listId,
        /** ADD_TAG / REMOVE_TAG 时使用 */
        List<String> tagIds,
        /** SET_PRIORITY 时必填 */
        Priority priority
) {
    public enum BatchAction {
        COMPLETE,
        REOPEN,
        DELETE,
        MOVE,
        ADD_TAG,
        REMOVE_TAG,
        SET_PRIORITY
    }
}
