/*
 * 文件说明：城市/学历归一化测试：覆盖北京顺义区、河北石家庄、本科在读等输入。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LocationNormalizerTest {

    @Test
    void normalizesResumeCityToCityLevel() {
        assertEquals("北京", LocationNormalizer.normalizeCity("北京顺义区"));
        assertEquals("北京", LocationNormalizer.normalizeCity("北京市顺义区"));
        assertEquals("石家庄", LocationNormalizer.normalizeCity("河北石家庄"));
        assertEquals("石家庄", LocationNormalizer.normalizeCity("河北省石家庄市"));
        assertEquals("长春", LocationNormalizer.normalizeCity("吉林省长春市"));
        assertEquals("杭州", LocationNormalizer.normalizeCity("杭州"));
        assertNull(LocationNormalizer.normalizeCity("河北"));
    }

    @Test
    void normalizesInStudyEducationToControlledValue() {
        assertEquals("本科", LocationNormalizer.normalizeEducation("本科（在读）"));
        assertEquals("硕士", LocationNormalizer.normalizeEducation("硕士研究生"));
        assertEquals("大专", LocationNormalizer.normalizeEducation("专科"));
        assertEquals("本科", LocationNormalizer.normalizeResumeDegree("本科（在读）"));
        assertEquals("高中及以下", LocationNormalizer.normalizeResumeDegree("高中"));
        assertEquals("硕士", LocationNormalizer.normalizeResumeDegree("硕士在读"));
    }
}
