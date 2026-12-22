package com.cloudtodo.entity;

import com.cloudtodo.entity.*;
import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 双 ID、物理列、布尔类型与关联类型的基础规范校验。 */
class SchemaConventionTest {
    private static final List<Class<? extends BaseEntity>> ENTITIES = List.of(
            User.class, Folder.class, TodoList.class, Tag.class, TodoTask.class, TaskStep.class, Attachment.class, ApiKey.class,
            Habit.class, HabitCheckin.class, FocusSession.class);

    @Test
    void baseColumnsAndTypesFollowConvention() throws Exception {
        assertEquals(Long.class, BaseEntity.class.getDeclaredField("id").getType());
        assertNotNull(BaseEntity.class.getDeclaredField("id").getAnnotation(Id.class));
        assertEquals(String.class, BaseEntity.class.getDeclaredField("externalId").getType());
        assertEquals(Boolean.class, BaseEntity.class.getDeclaredField("deleted").getType());
        assertEquals(Boolean.class, BaseEntity.class.getDeclaredField("status").getType());
        assertEquals(LocalDateTime.class, BaseEntity.class.getDeclaredField("createTime").getType());
        assertEquals(LocalDateTime.class, BaseEntity.class.getDeclaredField("updateTime").getType());
        assertEquals("create_time", BaseEntity.class.getDeclaredField("createTime").getAnnotation(Column.class).name());
        assertEquals("update_time", BaseEntity.class.getDeclaredField("updateTime").getAnnotation(Column.class).name());
        assertEquals("id", BaseEntity.class.getDeclaredField("id").getAnnotation(Column.class).name());
        assertEquals("external_id", BaseEntity.class.getDeclaredField("externalId").getAnnotation(Column.class).name());
    }

    @Test
    void associationsUseInternalLongIds() throws Exception {
        assertTrue(Arrays.stream(TodoTask.class.getDeclaredFields()).anyMatch(f -> f.getType() == User.class && f.isAnnotationPresent(ManyToOne.class)));
        assertDoesNotThrow(() -> TodoTask.class.getDeclaredField("repeatSourceId"));
        assertEquals(Long.class, TodoTask.class.getDeclaredField("repeatSourceId").getType());
        java.lang.reflect.ParameterizedType tagType = (java.lang.reflect.ParameterizedType) TodoTask.class.getDeclaredField("tagIds").getGenericType();
        assertEquals(Long.class, tagType.getActualTypeArguments()[0]);
    }

    @Test
    void externalAccessorRemainsUuid() {
        User user = User.builder().externalId("550e8400-e29b-41d4-a716-446655440000").build();
        assertEquals("550e8400-e29b-41d4-a716-446655440000", user.getId());
        assertNull(user.getIdInternal());
    }
}
