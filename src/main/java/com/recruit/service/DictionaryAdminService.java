/*
 * 文件说明：后台岗位/行业字典管理：新增、停用/启用、排序和分类，供表单与搜索统一使用。
 * 主要公开能力：listAll、create、update。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.common.BizException;
import com.recruit.domain.DictionaryOption;
import com.recruit.dto.Dtos;
import com.recruit.mapper.DictionaryMapper;
import com.recruit.security.AuthUser;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class DictionaryAdminService {

    private final DictionaryMapper dictionaryMapper;
    private final AuditService auditService;

    public DictionaryAdminService(DictionaryMapper dictionaryMapper, AuditService auditService) {
        this.dictionaryMapper = dictionaryMapper;
        this.auditService = auditService;
    }

    // 方法说明：listAll：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public List<DictionaryOption> listAll() {
        return dictionaryMapper.listAll();
    }

    // 方法说明：create：创建或提交对应业务数据；参数校验和副作用见方法实现。
    public DictionaryOption create(Dtos.DictionaryOptionRequest req, AuthUser admin) {
        if (req == null) {
            throw BizException.badRequest("请求内容为空");
        }
        String type = normalizeType(req.optionType());
        String name = requireName(req.name());
        if (dictionaryMapper.findByName(type, name) != null) {
            throw BizException.conflict("该字典项已存在");
        }
        DictionaryOption option = new DictionaryOption();
        option.setOptionType(type);
        option.setCategory(category(type, req.category()));
        option.setName(name);
        option.setSort(req.sort() == null ? 0 : req.sort());
        option.setActive(req.active() == null || req.active());
        dictionaryMapper.insert(option);
        auditService.log(admin.userId(), admin.role(), "DICTIONARY_OPTION_CREATE", "DICTIONARY", option.getId(),
                Map.of("optionType", type, "name", name, "category", String.valueOf(option.getCategory())));
        return dictionaryMapper.findById(option.getId());
    }

    // 方法说明：update：更新、同步或初始化对应数据；保持已有业务约束。
    public DictionaryOption update(Long id, Dtos.DictionaryOptionUpdateRequest req, AuthUser admin) {
        DictionaryOption existing = id == null ? null : dictionaryMapper.findById(id);
        if (existing == null) {
            throw BizException.notFound("字典项不存在");
        }
        if (req == null) {
            throw BizException.badRequest("请求内容为空");
        }
        existing.setCategory(category(existing.getOptionType(), req.category()));
        existing.setSort(req.sort() == null ? existing.getSort() : req.sort());
        if (req.active() != null) {
            existing.setActive(req.active());
        }
        dictionaryMapper.update(existing);
        auditService.log(admin.userId(), admin.role(), "DICTIONARY_OPTION_UPDATE", "DICTIONARY", id,
                Map.of("optionType", existing.getOptionType(), "name", existing.getName(),
                        "active", Boolean.TRUE.equals(existing.getActive()), "sort", existing.getSort()));
        return dictionaryMapper.findById(id);
    }

    private String normalizeType(String value) {
        String type = value == null ? "" : value.trim().toUpperCase();
        if (!"INDUSTRY".equals(type) && !"JOB_POSITION".equals(type)) {
            throw BizException.badRequest("不支持的字典类型");
        }
        return type;
    }

    private String requireName(String value) {
        if (value == null || value.isBlank()) {
            throw BizException.badRequest("字典名称不能为空");
        }
        String name = value.trim();
        if (name.length() > 100) {
            throw BizException.badRequest("字典名称最多 100 个字符");
        }
        return name;
    }

    private String category(String type, String value) {
        if ("INDUSTRY".equals(type)) {
            return null;
        }
        String category = value == null || value.isBlank() ? "其他" : value.trim();
        if (category.length() > 32) {
            throw BizException.badRequest("分类最多 32 个字符");
        }
        return category;
    }
}
