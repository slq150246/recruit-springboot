/*
 * 文件说明：岗位文本工具：拼接、标准化搜索文本和描述片段。
 * 主要公开能力：buildSearchText。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.util;

public final class JobTexts {

    private JobTexts() {
    }

    // 方法说明：buildSearchText：创建或提交对应业务数据；参数校验和副作用见方法实现。
    public static String buildSearchText(String title, String positionName, String description, String requirements,
                                         String skills, String city, String industry, String companyName) {
        return String.join(" ",
                nullToEmpty(title),
                nullToEmpty(positionName),
                nullToEmpty(description),
                nullToEmpty(requirements),
                nullToEmpty(skills),
                nullToEmpty(city),
                nullToEmpty(industry),
                nullToEmpty(companyName)).trim();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
