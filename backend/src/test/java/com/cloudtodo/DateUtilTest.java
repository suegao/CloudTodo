package com.cloudtodo;

import com.cloudtodo.util.DateUtil;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 宽松日期解析工具测试。
 */
class DateUtilTest {

    @Test
    void parseDateVariants() {
        assertEquals(LocalDate.of(2026, 11, 19), DateUtil.parseDate("2026-11-19"));
        assertEquals(LocalDate.of(2026, 11, 19), DateUtil.parseDate("2026-11-19T09:30:00"));
        assertEquals(LocalDate.of(2026, 11, 19), DateUtil.parseDate("  2026-11-19  "));
        assertNull(DateUtil.parseDate(null));
        assertNull(DateUtil.parseDate(""));
        assertNull(DateUtil.parseDate("   "));
    }

    @Test
    void parseDateTimeVariants() {
        assertEquals(LocalDateTime.of(2026, 11, 19, 9, 30), DateUtil.parseDateTime("2026-11-19T09:30"));
        assertEquals(LocalDateTime.of(2026, 11, 19, 9, 30, 0), DateUtil.parseDateTime("2026-11-19T09:30:00"));
        assertEquals(LocalDateTime.of(2026, 11, 19, 9, 30), DateUtil.parseDateTime("2026-11-19T09:30:00Z"));
        assertEquals(LocalDateTime.of(2026, 11, 19, 0, 0), DateUtil.parseDateTime("2026-11-19"));
        assertNull(DateUtil.parseDateTime(null));
        assertNull(DateUtil.parseDateTime(""));
    }

    @Test
    void invalidValuesThrow() {
        assertThrows(IllegalArgumentException.class, () -> DateUtil.parseDate("not-a-date"));
        assertThrows(IllegalArgumentException.class, () -> DateUtil.parseDateTime("not-a-date"));
    }

    @Test
    void parseSince() {
        assertEquals(Instant.EPOCH, DateUtil.parseSince(null));
        assertEquals(Instant.EPOCH, DateUtil.parseSince(""));
        assertEquals(Instant.EPOCH, DateUtil.parseSince("0"));
        assertEquals(Instant.EPOCH, DateUtil.parseSince("epoch"));
        assertEquals(Instant.EPOCH, DateUtil.parseSince("garbage"));
        Instant t = Instant.parse("2026-11-19T10:00:00Z");
        assertEquals(t, DateUtil.parseSince("2026-11-19T10:00:00Z"));
    }
}
