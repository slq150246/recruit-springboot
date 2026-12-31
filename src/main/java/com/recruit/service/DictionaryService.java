/*
 * 文件说明：岗位/行业标准字典查询与校验：发布和求职时只接受系统内置项。
 * 主要公开能力：seedDefaults、options、jobPositionNames、industries、requireIndustry、requireJobPosition、requireIndustries、requireJobPositions、canonicalIndustry、canonicalJobPosition、canonicalJobPositions、canonicalIndustries。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.common.BizException;
import com.recruit.domain.DictionaryOption;
import com.recruit.mapper.DictionaryMapper;
import com.recruit.util.PositionCatalog;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Service
public class DictionaryService {

    public record JobPosition(String category, String name) {
    }

    private static final String INDUSTRY = "INDUSTRY";
    private static final String JOB_POSITION = "JOB_POSITION";

    private static final List<String> DEFAULT_INDUSTRIES = List.of(
            "互联网", "软件", "人工智能", "大数据", "云计算", "信息安全",
            "电子商务", "游戏", "文化传媒", "广告营销",
            "银行", "保险", "证券", "基金", "金融科技",
            "制造", "汽车", "电子/半导体", "通信", "能源", "化工", "环保",
            "医疗健康", "生物医药", "教育", "物流", "房地产", "建筑",
            "零售", "餐饮", "旅游", "人力资源服务", "外包服务",
            "政府/公共事业", "非营利组织", "其他"
    );

    private static final List<JobPosition> DEFAULT_JOB_POSITIONS = List.of(
            new JobPosition("技术研发", "Java 后端工程师"),
            new JobPosition("技术研发", "Java 开发工程师"),
            new JobPosition("技术研发", "后端开发工程师"),
            new JobPosition("技术研发", "前端开发工程师"),
            new JobPosition("技术研发", "全栈工程师"),
            new JobPosition("技术研发", "Python 开发工程师"),
            new JobPosition("技术研发", "Go 开发工程师"),
            new JobPosition("技术研发", "C++ 开发工程师"),
            new JobPosition("技术研发", "Android 开发工程师"),
            new JobPosition("技术研发", "iOS 开发工程师"),
            new JobPosition("技术研发", "测试工程师"),
            new JobPosition("技术研发", "运维工程师"),
            new JobPosition("技术研发", "DevOps 工程师"),
            new JobPosition("技术研发", "算法工程师"),
            new JobPosition("技术研发", "数据分析师"),
            new JobPosition("技术研发", "数据开发工程师"),
            new JobPosition("技术研发", "架构师"),
            new JobPosition("技术研发", "技术经理"),
            new JobPosition("技术研发", "网络安全工程师"),
            new JobPosition("产品设计", "产品经理"),
            new JobPosition("产品设计", "产品专员"),
            new JobPosition("产品设计", "UI 设计师"),
            new JobPosition("产品设计", "UX 设计师"),
            new JobPosition("产品设计", "交互设计师"),
            new JobPosition("产品设计", "项目经理"),
            new JobPosition("运营市场", "运营专员"),
            new JobPosition("运营市场", "内容运营"),
            new JobPosition("运营市场", "用户运营"),
            new JobPosition("运营市场", "活动运营"),
            new JobPosition("运营市场", "电商运营"),
            new JobPosition("运营市场", "新媒体运营"),
            new JobPosition("运营市场", "市场营销"),
            new JobPosition("运营市场", "品牌经理"),
            new JobPosition("销售商务", "销售代表"),
            new JobPosition("销售商务", "销售经理"),
            new JobPosition("销售商务", "大客户经理"),
            new JobPosition("销售商务", "商务拓展"),
            new JobPosition("销售商务", "渠道经理"),
            new JobPosition("销售商务", "客户成功经理"),
            new JobPosition("人力行政", "招聘专员"),
            new JobPosition("人力行政", "HRBP"),
            new JobPosition("人力行政", "人力资源经理"),
            new JobPosition("人力行政", "行政专员"),
            new JobPosition("人力行政", "行政经理"),
            new JobPosition("财务法务", "会计"),
            new JobPosition("财务法务", "财务经理"),
            new JobPosition("财务法务", "出纳"),
            new JobPosition("财务法务", "审计"),
            new JobPosition("财务法务", "法务"),
            new JobPosition("客服支持", "客服专员"),
            new JobPosition("客服支持", "客服经理"),
            new JobPosition("客服支持", "技术支持工程师"),
            new JobPosition("其他", "其他")
    );

    private static final Map<String, String> JOB_POSITION_ALIASES = Map.ofEntries(
            Map.entry("Java后端", "Java 后端工程师"),
            Map.entry("Java后端工程师", "Java 后端工程师"),
            Map.entry("后端开发", "后端开发工程师"),
            Map.entry("前端开发工程师（Vue）", "前端开发工程师"),
            Map.entry("前端开发", "前端开发工程师"),
            Map.entry("产品经理（企业服务方向）", "产品经理"),
            Map.entry("算法工程师（推荐方向）", "算法工程师"),
            Map.entry("Java 开发工程师（驻场某银行）", "Java 开发工程师"),
            Map.entry("Java 开发工程师（驻场）", "Java 开发工程师"),
            Map.entry("Java开发工程师", "Java 开发工程师")
    );

    private final DictionaryMapper dictionaryMapper;

    public DictionaryService(DictionaryMapper dictionaryMapper) {
        this.dictionaryMapper = dictionaryMapper;
    }

    // 方法说明：seedDefaults：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostConstruct
    public void seedDefaults() {
        try {
            int sort = 0;
            for (String name : DEFAULT_INDUSTRIES) {
                if (dictionaryMapper.findByName(INDUSTRY, name) == null) {
                    insertDefault(INDUSTRY, null, name, sort);
                }
                sort++;
            }
            sort = 0;
            for (PositionCatalog.Position position : PositionCatalog.STANDARD) {
                DictionaryOption existing = dictionaryMapper.findByName(JOB_POSITION, position.name());
                if (existing == null) {
                    insertDefault(JOB_POSITION, position.category(), position.name(), sort);
                } else if (!Boolean.TRUE.equals(existing.getActive())
                        || !Objects.equals(position.category(), existing.getCategory())
                        || !Objects.equals(sort, existing.getSort())) {
                    existing.setCategory(position.category());
                    existing.setSort(sort);
                    existing.setActive(true);
                    dictionaryMapper.update(existing);
                }
                sort++;
            }
            java.util.Set<String> legacyNames = DEFAULT_JOB_POSITIONS.stream()
                    .map(JobPosition::name)
                    .collect(java.util.stream.Collectors.toSet());
            for (DictionaryOption option : dictionaryMapper.listAll()) {
                if (JOB_POSITION.equals(option.getOptionType())
                        && !PositionCatalog.isStandard(option.getName())
                        && legacyNames.contains(option.getName())) {
                    dictionaryMapper.deleteById(option.getId());
                }
            }
        } catch (Exception e) {
            log.warn("Default dictionary seed skipped: {}", e.getMessage());
        }
    }

    private void insertDefault(String type, String category, String name, int sort) {
        DictionaryOption option = new DictionaryOption();
        option.setOptionType(type);
        option.setCategory(category);
        option.setName(name);
        option.setSort(sort);
        option.setActive(true);
        dictionaryMapper.insert(option);
    }

    // 方法说明：options：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> options() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("industries", industries());
        List<Map<String, Object>> positions = new ArrayList<>();
        for (DictionaryOption option : dictionaryMapper.listActive(JOB_POSITION)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("category", option.getCategory() == null ? "其他" : option.getCategory());
            item.put("name", option.getName());
            positions.add(item);
        }
        result.put("jobPositions", positions);
        return result;
    }

    // 方法说明：jobPositionNames：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public List<String> jobPositionNames() {
        return dictionaryMapper.listActive(JOB_POSITION).stream().map(DictionaryOption::getName).toList();
    }

    // 方法说明：industries：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public List<String> industries() {
        return dictionaryMapper.listActive(INDUSTRY).stream().map(DictionaryOption::getName).toList();
    }

    // 方法说明：requireIndustry：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public String requireIndustry(String value) {
        String canonical = canonicalIndustry(value);
        if (canonical == null) {
            throw BizException.badRequest("请选择系统内置的行业");
        }
        return canonical;
    }

    // 方法说明：requireJobPosition：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public String requireJobPosition(String value) {
        String canonical = canonicalJobPosition(value);
        if (canonical == null) {
            throw BizException.badRequest("请选择系统内置的岗位");
        }
        return canonical;
    }

    // 方法说明：requireIndustries：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public List<String> requireIndustries(List<String> values) {
        if (values == null) {
            return List.of();
        }
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                continue;
            }
            String canonical = canonicalIndustry(value);
            if (canonical == null) {
                throw BizException.badRequest("请选择系统内置的行业");
            }
            result.add(canonical);
        }
        return new ArrayList<>(result);
    }

    // 方法说明：requireJobPositions：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public List<String> requireJobPositions(List<String> values) {
        if (values == null) {
            return List.of();
        }
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                continue;
            }
            String canonical = canonicalJobPosition(value);
            if (canonical == null) {
                throw BizException.badRequest("请选择系统内置的岗位");
            }
            result.add(canonical);
        }
        return new ArrayList<>(result);
    }

    // 方法说明：canonicalIndustry：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public String canonicalIndustry(String value) {
        if (value == null) {
            return null;
        }
        DictionaryOption option = dictionaryMapper.findByName(INDUSTRY, value.trim());
        return option != null && Boolean.TRUE.equals(option.getActive()) ? option.getName() : null;
    }

    // 方法说明：canonicalJobPosition：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public String canonicalJobPosition(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        DictionaryOption option = dictionaryMapper.findByName(JOB_POSITION, trimmed);
        if (option != null && Boolean.TRUE.equals(option.getActive())) {
            return option.getName();
        }
        String standard = PositionCatalog.standard(trimmed);
        if (standard == null) {
            return null;
        }
        DictionaryOption standardOption = dictionaryMapper.findByName(JOB_POSITION, standard);
        return standardOption != null && Boolean.TRUE.equals(standardOption.getActive())
                ? standardOption.getName() : null;
    }

    // 方法说明：canonicalJobPositions：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public List<String> canonicalJobPositions(List<String> values) {
        if (values == null) {
            return List.of();
        }
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String value : values) {
            String canonical = canonicalJobPosition(value);
            if (canonical != null) {
                result.add(canonical);
            }
        }
        return new ArrayList<>(result);
    }

    // 方法说明：canonicalIndustries：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public List<String> canonicalIndustries(List<String> values) {
        if (values == null) {
            return List.of();
        }
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String value : values) {
            String canonical = canonicalIndustry(value);
            if (canonical != null) {
                result.add(canonical);
            }
        }
        return new ArrayList<>(result);
    }
}
