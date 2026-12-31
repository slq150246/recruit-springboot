/*
 * 文件说明：岗位名称标准目录和旧名称映射工具。
 * 主要公开能力：isStandard、standard、standardOrOther。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.util;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Standard job families. Companies publish their own job title after selecting
 * one of these standard positions; candidates choose at most three standard
 * positions as expectations.
 */
public final class PositionCatalog {

    public record Position(String category, String name) {
    }

    public static final List<Position> STANDARD = List.of(
            new Position("技术研发", "Java开发"),
            new Position("技术研发", "Java全栈"),
            new Position("技术研发", "前端工程师"),
            new Position("技术研发", "后端工程师"),
            new Position("技术研发", "全栈工程师"),
            new Position("技术研发", "Python开发"),
            new Position("技术研发", "Go开发"),
            new Position("技术研发", "C++开发"),
            new Position("技术研发", "移动端开发"),
            new Position("技术研发", "测试工程师"),
            new Position("技术研发", "运维工程师"),
            new Position("技术研发", "算法工程师"),
            new Position("技术研发", "数据分析"),
            new Position("技术研发", "网络安全"),
            new Position("产品设计", "产品经理"),
            new Position("产品设计", "UI设计"),
            new Position("产品设计", "UX设计"),
            new Position("产品设计", "项目经理"),
            new Position("运营市场", "运营"),
            new Position("运营市场", "市场营销"),
            new Position("运营市场", "内容运营"),
            new Position("运营市场", "新媒体运营"),
            new Position("销售商务", "销售"),
            new Position("销售商务", "商务拓展"),
            new Position("销售商务", "客户成功"),
            new Position("人力行政", "人力资源"),
            new Position("人力行政", "行政"),
            new Position("财务法务", "财务"),
            new Position("财务法务", "法务"),
            new Position("财务法务", "审计"),
            new Position("客服支持", "客服"),
            new Position("客服支持", "技术支持"),
            new Position("其他", "其他")
    );

    private static final Map<String, String> LEGACY = new LinkedHashMap<>();

    static {
        legacy("Java 后端工程师", "Java开发");
        legacy("Java 开发工程师", "Java开发");
        legacy("Java开发工程师", "Java开发");
        legacy("Java后端", "Java开发");
        legacy("Java后端工程师", "Java开发");
        legacy("Java 开发工程师（驻场某银行）", "Java开发");
        legacy("Java 开发工程师（驻场）", "Java开发");
        legacy("前端开发工程师", "前端工程师");
        legacy("前端开发工程师（Vue）", "前端工程师");
        legacy("前端开发", "前端工程师");
        legacy("后端开发工程师", "后端工程师");
        legacy("后端开发", "后端工程师");
        legacy("全栈工程师", "全栈工程师");
        legacy("Python 开发工程师", "Python开发");
        legacy("Go 开发工程师", "Go开发");
        legacy("C++ 开发工程师", "C++开发");
        legacy("Android 开发工程师", "移动端开发");
        legacy("iOS 开发工程师", "移动端开发");
        legacy("测试工程师", "测试工程师");
        legacy("运维工程师", "运维工程师");
        legacy("DevOps 工程师", "运维工程师");
        legacy("算法工程师", "算法工程师");
        legacy("算法工程师（推荐方向）", "算法工程师");
        legacy("数据分析师", "数据分析");
        legacy("数据开发工程师", "数据分析");
        legacy("架构师", "后端工程师");
        legacy("技术经理", "后端工程师");
        legacy("网络安全工程师", "网络安全");
        legacy("产品经理", "产品经理");
        legacy("产品经理（企业服务方向）", "产品经理");
        legacy("产品专员", "产品经理");
        legacy("UI 设计师", "UI设计");
        legacy("UX 设计师", "UX设计");
        legacy("交互设计师", "UX设计");
        legacy("项目经理", "项目经理");
        legacy("运营专员", "运营");
        legacy("内容运营", "内容运营");
        legacy("用户运营", "运营");
        legacy("活动运营", "运营");
        legacy("电商运营", "运营");
        legacy("新媒体运营", "新媒体运营");
        legacy("市场营销", "市场营销");
        legacy("品牌经理", "市场营销");
        legacy("销售代表", "销售");
        legacy("销售经理", "销售");
        legacy("大客户经理", "销售");
        legacy("商务拓展", "商务拓展");
        legacy("渠道经理", "商务拓展");
        legacy("客户成功经理", "客户成功");
        legacy("招聘专员", "人力资源");
        legacy("HRBP", "人力资源");
        legacy("人力资源经理", "人力资源");
        legacy("行政专员", "行政");
        legacy("行政经理", "行政");
        legacy("会计", "财务");
        legacy("财务经理", "财务");
        legacy("出纳", "财务");
        legacy("审计", "审计");
        legacy("法务", "法务");
        legacy("客服专员", "客服");
        legacy("客服经理", "客服");
        legacy("技术支持工程师", "技术支持");
        legacy("其他", "其他");
    }

    private PositionCatalog() {
    }

    private static void legacy(String oldName, String standardName) {
        LEGACY.put(oldName.trim().toLowerCase(Locale.ROOT), standardName);
    }

    // 方法说明：isStandard：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static boolean isStandard(String value) {
        if (value == null) {
            return false;
        }
        String normalized = value.trim();
        return STANDARD.stream().anyMatch(position -> position.name().equals(normalized));
    }

    /**
     * Canonical standard position for a legacy or current position name.
     */
    public static String standard(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (isStandard(trimmed)) {
            return trimmed;
        }
        return LEGACY.get(trimmed.toLowerCase(Locale.ROOT));
    }

    // 方法说明：standardOrOther：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static String standardOrOther(String value) {
        String result = standard(value);
        return result == null ? "其他" : result;
    }
}
