/*
 * 文件说明：公共选项接口：岗位、行业、城市等前端基础选项。
 * 主要公开能力：options。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.controller;

import com.recruit.common.ApiResponse;
import com.recruit.service.DictionaryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/meta")
public class MetaController {

    private final DictionaryService dictionaryService;

    public MetaController(DictionaryService dictionaryService) {
        this.dictionaryService = dictionaryService;
    }

    // 方法说明：options：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/options")
    public ApiResponse<Map<String, Object>> options() {
        return ApiResponse.ok(dictionaryService.options());
    }
}
