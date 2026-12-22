package com.cloudtodo.mcp;

import com.cloudtodo.dto.FolderDto;
import com.cloudtodo.dto.HabitCheckinDto;
import com.cloudtodo.dto.HabitDto;
import com.cloudtodo.dto.ListDto;
import com.cloudtodo.dto.StepDto;
import com.cloudtodo.dto.TaskDto;
import com.cloudtodo.service.FocusSessionService;
import com.cloudtodo.service.FocusStatsService;
import com.cloudtodo.service.FolderService;
import com.cloudtodo.service.HabitService;
import com.cloudtodo.service.TodoListService;
import com.cloudtodo.service.TodoTaskService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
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
    private final HabitService habitService;
    private final FocusSessionService focusSessionService;
    private final FocusStatsService focusStatsService;

    // ==================== 工具元数据 ====================

    /** 已注册的工具名集合（Controller 用于未知工具的 -32602 判定） */
    public Set<String> toolNames() {
        return Set.of("list_folders", "create_folder", "list_lists",
                "create_list", "list_tasks", "get_task", "create_task",
                "list_habits", "list_habit_checkins", "list_focus_sessions",
                "create_habit", "checkin_habit", "update_habit", "focus_summary");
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
                        createTaskArgs, List.of("title")),
                tool("list_habits",
                        "列出我的每日习惯。默认不含已归档；includeArchived=true 时一并返回。"
                                + "返回 id、名称、图标、主题色、归档状态、创建/更新时间。",
                        Map.of(
                                "includeArchived", prop("boolean", "是否包含已归档习惯，默认 false")
                        ), List.of()),
                tool("list_habit_checkins",
                        "查看习惯打卡记录（仅未删除）。habitId 不传表示当前用户全部习惯；"
                                + "from/to 为 YYYY-MM-DD 闭区间，可不传；completedOnly=true 只看已打卡的日期。",
                        Map.of(
                                "habitId", prop("string", "习惯 id（来自 list_habits）；不传表示全部习惯"),
                                "from", prop("string", "起始日期（含），格式 YYYY-MM-DD"),
                                "to", prop("string", "结束日期（含），格式 YYYY-MM-DD"),
                                "completedOnly", prop("boolean", "只看已打卡（completed=true）的记录，默认 false")
                        ), List.of()),
                tool("list_focus_sessions",
                        "查询已结束的专注记录。from/to 必填（YYYY-MM-DD 闭区间），taskId 可选（来自 list_tasks）。"
                                + "返回任务标题快照、计划/实际时长（秒）、状态 COMPLETED（自然完成）/STOPPED（提前结束）。",
                        Map.of(
                                "from", prop("string", "起始日期（含），格式 YYYY-MM-DD，必填"),
                                "to", prop("string", "结束日期（含），格式 YYYY-MM-DD，必填"),
                                "taskId", prop("string", "只看某个任务的专注记录（来自 list_tasks）")
                        ), List.of("from", "to")),
                tool("create_habit",
                        "创建每日习惯。返回新习惯（含 id，可用于 checkin_habit）。"
                                + "name 最长 128 字符，icon 最长 32 字符，color 仅支持 #RGB / #RRGGBB。",
                        Map.of(
                                "name", prop("string", "习惯名称（必填，最长 128 字符）"),
                                "icon", prop("string", "图标，单个 Emoji 字符，如 📚"),
                                "color", prop("string", "主题色，如 #3b6fd4")
                        ), List.of("name")),
                tool("checkin_habit",
                        "打卡/取消打卡某一天。date 不传为服务器当天；completed 默认 true，传 false 表示取消打卡。"
                                + "同一习惯同一天只有一条记录（幂等）；已归档习惯不能打卡。",
                        Map.of(
                                "habitId", prop("string", "习惯 id（必填，来自 list_habits）"),
                                "date", prop("string", "打卡日期，格式 YYYY-MM-DD；不传为服务器当天"),
                                "completed", prop("boolean", "true=打卡（默认），false=取消打卡")
                        ), List.of("habitId")),
                tool("update_habit",
                        "更新习惯；未传的字段保持原值（不会清空）。archived=true 归档、false 恢复；name 必填。",
                        Map.of(
                                "habitId", prop("string", "习惯 id（必填，来自 list_habits）"),
                                "name", prop("string", "习惯名称（必填，最长 128 字符）"),
                                "icon", prop("string", "图标，最长 32 字符"),
                                "color", prop("string", "主题色 #RGB / #RRGGBB；传空字符串表示清除"),
                                "archived", prop("boolean", "true 归档 / false 恢复；不传保持原值")
                        ), List.of("habitId", "name")),
                tool("focus_summary",
                        "专注统计：今日专注分钟与完成番茄数，以及近 N 天（默认 7，最多 90）逐日明细。"
                                + "minutes 为实际专注分钟（向下取整），完成番茄只计自然完成的记录。",
                        Map.of(
                                "days", prop("integer", "统计天数 1–90，默认 7（含 endDate 当天）"),
                                "endDate", prop("string", "统计截止日（含），格式 YYYY-MM-DD；不传为服务器当天")
                        ), List.of()));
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
            case "list_habits" -> habitService.list(Boolean.TRUE.equals(boolValue(a, "includeArchived")));
            case "list_habit_checkins" -> listHabitCheckins(a);
            case "list_focus_sessions" -> listFocusSessions(a);
            case "create_habit" -> createHabit(a);
            case "checkin_habit" -> checkinHabit(a);
            case "update_habit" -> updateHabit(a);
            case "focus_summary" -> focusSummary(a);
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

    // ==================== 习惯 / 打卡 / 专注 实现 ====================

    /** list_habit_checkins 实现：校验日期区间后委托习惯服务（habitId 为空表示全部习惯） */
    private List<HabitCheckinDto> listHabitCheckins(JsonNode args) {
        LocalDate from = date(args, "from");
        LocalDate to = date(args, "to");
        checkRange(from, to);
        return habitService.listCheckins(text(args, "habitId"), from, to,
                Boolean.TRUE.equals(boolValue(args, "completedOnly")));
    }

    /** list_focus_sessions 实现：from/to 必填，区间非法转成可读错误 */
    private Object listFocusSessions(JsonNode args) {
        LocalDate from = requireDate(args, "from", "缺少必填参数 from（YYYY-MM-DD）");
        LocalDate to = requireDate(args, "to", "缺少必填参数 to（YYYY-MM-DD）");
        checkRange(from, to);
        return focusSessionService.list(from, to, text(args, "taskId"));
    }

    /** create_habit 实现：名称/图标长度与颜色校验后委托习惯服务（id 由服务端生成） */
    private HabitDto createHabit(JsonNode args) {
        String name = requireText(args, "name", "缺少必填参数 name（习惯名称不能为空）");
        checkLength(name, 128, "习惯名称");
        String icon = text(args, "icon");
        if (icon != null) {
            checkLength(icon, 32, "习惯图标");
        }
        return habitService.create(new HabitDto.HabitRequest(null, name.trim(), icon, color(args, "color")));
    }

    /** checkin_habit 实现：date 缺省为服务器当天，completed 缺省 true（MCP 无设备本地时区，按服务端日期） */
    private HabitCheckinDto checkinHabit(JsonNode args) {
        String habitId = requireText(args, "habitId", "缺少必填参数 habitId（习惯 id 不能为空）");
        LocalDate day = date(args, "date");
        Boolean completed = boolValue(args, "completed");
        return habitService.setCheckin(habitId, day == null ? LocalDate.now() : day,
                new HabitCheckinDto.CheckinRequest(null, completed == null || completed));
    }

    /** update_habit 实现：未传字段保持原值，避免 Agent 只改归档状态时把名称/图标/颜色清空 */
    private HabitDto updateHabit(JsonNode args) {
        String habitId = requireText(args, "habitId", "缺少必填参数 habitId（习惯 id 不能为空）");
        String name = requireText(args, "name", "缺少必填参数 name（习惯名称不能为空）");
        checkLength(name, 128, "习惯名称");
        HabitDto current = habitService.get(habitId);
        String icon = args.has("icon") ? text(args, "icon") : current.icon();
        if (icon != null) {
            checkLength(icon, 32, "习惯图标");
        }
        String color = args.has("color") ? color(args, "color") : current.color();
        Boolean archived = boolValue(args, "archived");
        return habitService.update(habitId, new HabitDto.HabitUpdateRequest(
                name.trim(), icon, color, archived == null ? current.archived() : archived));
    }

    /** focus_summary 实现：天数越界等参数错误转成可读错误 */
    private Object focusSummary(JsonNode args) {
        Integer days = intValue(args, "days");
        LocalDate endDate = date(args, "endDate");
        try {
            return focusStatsService.summary(days, endDate);
        } catch (IllegalArgumentException e) {
            throw new McpToolException(e.getMessage());
        }
    }

    /** 日期区间校验：from 晚于 to 直接拒绝，避免把非法区间透传给服务层 */
    private static void checkRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new McpToolException("from 不能晚于 to");
        }
    }

    /** 解析可选日期参数；格式非法抛可读错误（而不是变成 500） */
    private static LocalDate date(JsonNode args, String field) {
        String raw = text(args, field);
        if (raw == null) {
            return null;
        }
        try {
            return LocalDate.parse(raw);
        } catch (DateTimeParseException e) {
            throw new McpToolException(field + " 日期格式不正确，应为 YYYY-MM-DD: " + raw);
        }
    }

    /** 解析必填日期参数 */
    private static LocalDate requireDate(JsonNode args, String field, String message) {
        LocalDate value = date(args, field);
        if (value == null) {
            throw new McpToolException(message);
        }
        return value;
    }

    /** 颜色统一走 HabitDto 校验，把 IllegalArgumentException 转成可读的 MCP 错误 */
    private static String color(JsonNode args, String field) {
        try {
            return HabitDto.validateColor(text(args, field));
        } catch (IllegalArgumentException e) {
            throw new McpToolException(e.getMessage());
        }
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
