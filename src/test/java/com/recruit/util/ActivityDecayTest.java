/*
 * 文件说明：活跃度衰减测试：覆盖 3/7/15/30 天边界与超过 30 天隐藏。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActivityDecayTest {

    private final LocalDateTime now = LocalDateTime.of(2026, 12, 30, 12, 0);

    @Test
    void followsThreeSevenFifteenThirtyDayBands() {
        assertEquals(1.0, ActivityDecay.evaluate(now.minusDays(3), now).factor());
        assertEquals(0.9, ActivityDecay.evaluate(now.minusDays(4), now).factor());
        assertEquals(0.9, ActivityDecay.evaluate(now.minusDays(7), now).factor());
        assertEquals(0.75, ActivityDecay.evaluate(now.minusDays(8), now).factor());
        assertEquals(0.75, ActivityDecay.evaluate(now.minusDays(15), now).factor());
        assertEquals(0.55, ActivityDecay.evaluate(now.minusDays(16), now).factor());
        assertEquals(0.55, ActivityDecay.evaluate(now.minusDays(30), now).factor());
        assertFalse(ActivityDecay.evaluate(now.minusDays(30), now).hidden());
        assertTrue(ActivityDecay.evaluate(now.minusDays(31), now).hidden());
        assertTrue(ActivityDecay.evaluate(null, now).hidden());
    }
}
