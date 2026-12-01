package com.cloudtodo.mcp;

import com.cloudtodo.dto.FolderDto;
import com.cloudtodo.dto.ListDto;
import com.cloudtodo.dto.StepDto;
import com.cloudtodo.dto.TaskDto;
import com.cloudtodo.service.FolderService;
import com.cloudtodo.service.TodoListService;
import com.cloudtodo.service.TodoTaskService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * MCP 工具集：读取/创建任务、清单、分组。
 *
 * 只注入 Service 层，不直连 Repository；数据隔离完全依赖 Service 内的
 * CurrentUserService（JWT 用户上下文），工具本身不做鉴权判断。
 * 新增工具：在 definitions() 注册元数据，在 execute() 加分发分支即可。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class McpToolHandlers {

    /** 工具内可预见的错误（参数缺失/非法等），由 Controller 转成 isError=true 的结果 */
    public static class McpToolException extends RuntimeException {
        public McpToolException(String message) {
            super(message);
        }
    }

    private final FolderService folderService;
    private final TodoListService listService;
    private final TodoTaskService taskService;

    // ==================== 工具元数据 ====================

    /** 已注册的工具名集合（Controller 用于未知工具的 -32602 判定） */
    public Set<String> toolNames() {
        return Set.of("list_folders", "create_folder", "list_lists",
                "create_list", "list_tasks", "get_task", "create_task");
    }

    /** tools/list 返回的工具定义（JSON Schema 描述入参） */
    public List<Map<String, Object>> definitions() {
        Map<String, Object> createTaskArgs = new LinkedHashMap<>();
        createTaskArgs.put("title", prop("string", "任务标题（必填，最长 512 字符）"));
        createTaskArgs.put("listId", prop("string", "所属清单 id（来自 list_lists）；不传表示未归类"));
        createTaskArgs.put("notes", prop("string", "备注"));
        createTaskArgs.put("dueDate", prop("string", "截止日期，格式 YYYY-MM-DD"));
        createTaskArgs.put("dueTime", prop("string", "任务开始时间，格式 HH:mm（如 15:00）；可空 = 全天任务"));
        createTaskArgs.put("dueEndTime", prop("string", "任务结束时间，格式 HH:mm；需晚于 dueTime，可空"));
        createTaskArgs.put("reminderAt", prop("string", "提醒时间，格式 YYYY-MM-DDTHH:mm"));
        createTaskArgs.put("important", prop("boolean", "是否重要（星标）"));
        createTaskArgs.put("myDayDate", prop("string", "加入我的一天的日期，格式 YYYY-MM-DD"));
        createTaskArgs.put("repeatType", enumProp("重复类型", "NONE", "DAILY", "WEEKLY", "MONTHLY", "YEARLY"));
        createTaskArgs.put("repeatInterval", prop("integer", "重复间隔，如每 2 天传 2；默认 1"));
        createTaskArgs.put("sortOrder", prop("number", "手动排序权重，越小越靠前"));
        createTaskArgs.put("steps", Map.of(
                "type", "array",
                "description", "步骤子清单（全量替换语义：传入即按此列表覆盖）",
                "items", Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "title", prop("string", "步骤标题（必填）"),
                                "completed", prop("boolean", "是否已完成")
                        ),
                        "required", List.of("title")
                )
        ));
        return List.of(
                tool("list_folders",
                        "列出我的所有清单分组（文件夹）。返回 id、名称、排序权重、创建/更新时间。",
                        Map.of(), List.of()),
                tool("create_folder",
                        "创建清单分组。返回新分组（含 id，可用于 create_list 的 folderId）。",
                        Map.of(
                                "name", prop("string", "分组名称（必填，最长 128 字符）"),
                                "sortOrder", prop("number", "排序权重，越小越靠前；不传则按创建顺序")
                        ), List.of("name")),
                tool("list_lists",
                        "列出我的所有任务清单。返回 id、名称、所属分组 folderId、颜色、Emoji 图标。",
                        Map.of(), List.of()),
                tool("create_list",
                        "创建任务清单。返回新清单（含 id，可用于 create_task 的 listId）。",
                        Map.of(
                                "name", prop("string", "清单名称（必填，最长 128 字符）"),
                                "folderId", prop("string", "所属分组 id（来自 list_folders）；不传表示未分组"),
                                "color", prop("string", "颜色，十六进制如 #FF8C00；不传使用默认色"),
                                "icon", prop("string", "图标，单个 Emoji 字符，如 \uD83D\uDCCB")
                        ), List.of("name")),
                tool("list_tasks",
                        "查询任务列表。view=myday 我的一天 / important 重要 / planned 已计划 / all 全部 / "
                                + "completed 已完成 / trash 回收站 / calendar 日历区间（需 from/to，YYYY-MM-DD，含已完成）；"
                                + "不传 view 且不传 completed 时返回未完成任务。",
                        Map.of(
                                "listId", prop("string", "只看某个清单（来自 list_lists），优先于 view"),
                                "view", enumProp("智能视图",
                                        "myday", "important", "planned", "all", "completed", "trash", "calendar"),
                                "from", prop("string", "日历区间起始日期（view=calendar 时必填），格式 YYYY-MM-DD"),
                                "to", prop("string", "日历区间结束日期（view=calendar 时必填），格式 YYYY-MM-DD"),
                                "q", prop("string", "标题关键字搜索"),
                                "sort", enumProp("排序方式",
                                        "smart", "due", "importance", "alpha", "created", "manual")
                        ), List.of()),
                tool("get_task",
                        "获取任务详情：标题、备注、截止/提醒时间、重要、我的一天、完成状态、重复规则、"
                                + "步骤子清单、附件数。已删除任务返回错误。",
                        Map.of(
                                "id", prop("string", "任务 id（必填，来自 list_tasks）")
                        ), List.of("id")),
                tool("create_task",
                        "创建任务。日期格式 dueDate/reminderAt 如 \"2026-11-19\" / \"2026-11-19T09:00\"；"
                                + "repeatType 为 NONE/DAILY/WEEKLY/MONTHLY/YEARLY。返回新任务全字段。",
                        createTaskArgs, List.of("title")));
    }

    // ==================== 工具执行 ====================

    /**
     * 执行工具。返回 DTO（由 Controller 序列化为 JSON 文本）。
     * 业务异常（NotFoundException 等）向上抛，由 Controller 转 isError；
     * 参数问题直接抛 McpToolException。
     */
    public Object execute(String name, JsonNode args) {
        JsonNode a = args == null || !args.isObject() ? argsObject() : args;
        return switch (name) {
            case "list_folders" -> folderService.listForCurrentUser();
            case "create_folder" -> createFolder(a);
            case "list_lists" -> listService.listForCurrentUser();
            case "create_list" -> createList(a);
            case "list_tasks" -> taskService.listByView(
                    text(a, "view"), text(a, "listId"), null, text(a, "q"), null, text(a, "sort"),
                    text(a, "from"), text(a, "to"));
            case "get_task" -> taskService.get(requireText(a, "id", "缺少必填参数 id（任务 id 不能为空）"));
            case "create_task" -> createTask(a);
            default -> throw new McpToolException("未知工具: " + name);
        };
    }

    /** create_folder 实现：校验必填与长度后委托分组服务 */
    private FolderDto createFolder(JsonNode args) {
        String name = requireText(args, "name", "缺少必填参数 name（分组名称不能为空）");
        checkLength(name, 128, "分组名称");
        return folderService.create(new FolderDto.FolderRequest(name.trim(), doubleValue(args, "sortOrder")));
    }

    /** create_list 实现：校验必填与长度后委托清单服务 */
    private ListDto createList(JsonNode args) {
        String name = requireText(args, "name", "缺少必填参数 name（清单名称不能为空）");
        checkLength(name, 128, "清单名称");
        return listService.create(new ListDto.ListRequest(
                name.trim(), text(args, "folderId"), text(args, "color"), text(args, "icon")));
    }

    /** create_task 实现：校验标题与长度后委托任务服务（日期为宽松字符串） */
    private TaskDto createTask(JsonNode args) {
        String title = requireText(args, "title", "缺少必填参数 title（任务标题不能为空）");
        checkLength(title, 512, "任务标题");
        return taskService.create(new TaskDto.TaskRequest(
                null,
                text(args, "listId"),
                title.trim(),
                text(args, "notes"),
                text(args, "dueDate"),
                text(args, "dueTime"),
                text(args, "dueEndTime"),
                text(args, "reminderAt"),
                boolValue(args, "important"),
                null,
                text(args, "myDayDate"),
                false,
                text(args, "repeatType"),
                intValue(args, "repeatInterval"),
                null,
                null,
                null,
                null,
                null,
                doubleValue(args, "sortOrder"),
                null,
                parseSteps(args.path("steps")),
                false));
    }

    /** 解析 steps 数组；传了空数组 = 全量替换为空，与 Web 端语义一致 */
    private List<StepDto.StepRequest> parseSteps(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        if (!node.isArray()) {
            throw new McpToolException("steps 必须是数组，每项含 title");
        }
        List<StepDto.StepRequest> steps = new ArrayList<>();
        for (JsonNode item : node) {
            String title = item.path("title").asText(null);
            if (title == null || title.isBlank()) {
                throw new McpToolException("steps[].title 不能为空");
            }
            checkLength(title, 256, "步骤标题");
            steps.add(new StepDto.StepRequest(null, title.trim(), item.path("completed").asBoolean(false), null));
        }
        return steps;
    }

    // ==================== 参数读取助手 ====================

    /** args 缺失或非法时返回空对象节点（避免 NPE，交给工具内校验报错） */
    private static JsonNode argsObject() {
        return JsonNodeFactory.instance.objectNode();
    }

    /** 取字符串参数；缺失返回 null */
    private static String text(JsonNode args, String field) {
        JsonNode node = args.path(field);
        if (node.isMissingNode() || node.isNull()) {
            return null;
        }
        String value = node.asText(null);
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** 取必填字符串参数；缺失/空白抛 McpToolException（message 为客户端可读提示） */
    private static String requireText(JsonNode args, String field, String message) {
        String value = text(args, field);
        if (value == null) {
            throw new McpToolException(message);
        }
        return value;
    }

    /** 校验字符串长度上限，超限抛 McpToolException */
    private static void checkLength(String value, int max, String label) {
        if (value.length() > max) {
            throw new McpToolException(label + "长度不能超过 " + max + " 字符");
        }
    }

    /** 取布尔参数；缺失或类型不符返回 null */
    private static Boolean boolValue(JsonNode args, String field) {
        JsonNode node = args.path(field);
        if (node.isBoolean()) {
            return node.asBoolean();
        }
        return null;
    }

    /** 取整数参数（兼容小数截断）；缺失或类型不符返回 null */
    private static Integer intValue(JsonNode args, String field) {
        JsonNode node = args.path(field);
        if (node.isInt()) {
            return node.asInt();
        }
        if (node.isNumber()) {
            return (int) node.asLong();
        }
        return null;
    }

    /** 取数值参数；缺失或类型不符返回 null */
    private static Double doubleValue(JsonNode args, String field) {
        JsonNode node = args.path(field);
        if (node.isNumber()) {
            return node.asDouble();
        }
        return null;
    }

    // ==================== Schema 构造助手 ====================

    /** 构造单个工具定义（name + description + JSON Schema 入参） */
    private static Map<String, Object> tool(String name, String description,
                                            Map<String, Object> properties, List<String> required) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (!required.isEmpty()) {
            schema.put("required", required);
        }
        Map<String, Object> tool = new LinkedHashMap<>();
        tool.put("name", name);
        tool.put("description", description);
        tool.put("inputSchema", schema);
        return tool;
    }

    /** 构造 Schema 简单属性（type + description） */
    private static Map<String, Object> prop(String type, String description) {
        return Map.of("type", type, "description", description);
    }

    /** 构造 Schema 枚举属性（string + enum 取值列表） */
    private static Map<String, Object> enumProp(String description, String... values) {
        Map<String, Object> prop = new LinkedHashMap<>();
        prop.put("type", "string");
        prop.put("description", description);
        prop.put("enum", List.of(values));
        return prop;
    }
}
