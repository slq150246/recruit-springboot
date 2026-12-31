/*
 * 文件说明：举报接口：提交举报和查看我的举报。
 * 主要公开能力：create、mine。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.controller;

import com.recruit.common.ApiResponse;
import com.recruit.dto.Dtos;
import com.recruit.security.SecurityUtils;
import com.recruit.service.ReportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    // 方法说明：create：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @PostMapping
    public ApiResponse<Map<String, Object>> create(@RequestBody Dtos.ReportRequest req) {
        return ApiResponse.ok(reportService.create(req, SecurityUtils.current()));
    }

    // 方法说明：mine：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/mine")
    public ApiResponse<List<Map<String, Object>>> mine() {
        return ApiResponse.ok(reportService.listMine(SecurityUtils.current()));
    }
}
