/*
 * 文件说明：岗位公开接口：岗位搜索与岗位详情。
 * 主要公开能力：search、detail。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.controller;

import com.recruit.common.ApiResponse;
import com.recruit.common.PageResp;
import com.recruit.security.SecurityUtils;
import com.recruit.service.JobSearchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private final JobSearchService jobSearchService;

    public JobController(JobSearchService jobSearchService) {
        this.jobSearchService = jobSearchService;
    }

    // 方法说明：搜索入口：按当前查询条件召回、过滤、排序并返回分页结果。
    @GetMapping
    public ApiResponse<PageResp<Map<String, Object>>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) Integer salaryMin,
            @RequestParam(required = false) Integer salaryMax,
            @RequestParam(required = false) Boolean onlyDirect,
            @RequestParam(required = false) String employmentTypes,
            @RequestParam(required = false) Boolean active7d,
            @RequestParam(required = false) String workModes,
            @RequestParam(required = false) String companyTypes,
            @RequestParam(required = false) String industries,
            @RequestParam(required = false) String titles,
            @RequestParam(required = false) Boolean usePreferences,
            @RequestParam(required = false) Boolean relaxPreferences,
            @RequestParam(required = false) Boolean onlyVerified,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return ApiResponse.ok(jobSearchService.search(SecurityUtils.currentOrNull(), keyword, city,
                salaryMin, salaryMax, onlyDirect, employmentTypes, active7d, workModes, companyTypes,
                industries, titles, usePreferences, relaxPreferences, onlyVerified, page, size, sort));
    }

    // 方法说明：detail：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/{jobId}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long jobId) {
        return ApiResponse.ok(jobSearchService.detail(jobId, SecurityUtils.currentOrNull()));
    }
}
