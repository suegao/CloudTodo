package com.cloudtodo.util;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

/** 单实例雪花 ID：41 位毫秒时间戳 + 10 位机器号 + 12 位序列号。 */
@Component
public class SnowflakeIdGenerator {
    private static final long EPOCH = 1767225600000L;
    private static final long MACHINE_BITS = 10;
    private static final long SEQUENCE_BITS = 12;
    private static final long MAX_MACHINE = (1L << MACHINE_BITS) - 1;
    private static final long MAX_SEQUENCE = (1L << SEQUENCE_BITS) - 1;
    private final long machineId;
    private long lastTimestamp = -1L;
    private long sequence = 0L;

    public SnowflakeIdGenerator() {
        String configured = System.getenv("SNOWFLAKE_MACHINE_ID");
        long machine = configured == null ? (ProcessHandle.current().pid() & MAX_MACHINE) : Long.parseLong(configured);
        if (machine < 0 || machine > MAX_MACHINE) throw new IllegalArgumentException("SNOWFLAKE_MACHINE_ID 必须在 0-1023 之间");
        this.machineId = machine;
    }

    public synchronized long nextId() {
        long timestamp = Instant.now().toEpochMilli();
        if (timestamp < lastTimestamp) throw new IllegalStateException("系统时钟回拨，拒绝生成雪花 ID");
        if (timestamp == lastTimestamp) {
            sequence = (sequence + 1) & MAX_SEQUENCE;
            if (sequence == 0) timestamp = waitNextMillis(lastTimestamp);
        } else {
            sequence = 0L;
        }
        lastTimestamp = timestamp;
        return ((timestamp - EPOCH) << (MACHINE_BITS + SEQUENCE_BITS))
                | (machineId << SEQUENCE_BITS) | sequence;
    }

    private long waitNextMillis(long timestamp) {
        long now = Instant.now().toEpochMilli();
        while (now <= timestamp) now = Instant.now().toEpochMilli();
        return now;
    }
}
