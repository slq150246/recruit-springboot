/*
 * 文件说明：面试接口：列表、创建、改期、候选人确认/拒绝和招聘者处理改期。
 * 主要公开能力：list、create、createFromConversation、update、respond。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.controller;

import com.recruit.common.ApiResponse;
import com.recruit.dto.Dtos;
import com.recruit.security.SecurityUtils;
import com.recruit.service.InterviewService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class InterviewController {

    private final InterviewService interviewService;

    public InterviewController(InterviewService interviewService) {
        this.interviewService = interviewService;
    }

    // 方法说明：list：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    @GetMapping("/interviews")
    public ApiResponse<List<Map<String, Object>>> list() {
        return ApiResponse.ok(interviewService.list(SecurityUtils.current()));
    }

    // 方法说明：create：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @PostMapping("/recruiter/applications/{applicationId}/interviews")
    public ApiResponse<Map<String, Object>> create(@PathVariable Long applicationId,
                                                    @RequestBody Dtos.InterviewCreateRequest req) {
        return ApiResponse.ok(interviewService.create(applicationId, req, SecurityUtils.current()));
    }

    // 方法说明：createFromConversation：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @PostMapping("/recruiter/conversations/{conversationId}/interviews")
    public ApiResponse<Map<String, Object>> createFromConversation(
            @PathVariable Long conversationId,
            @RequestBody Dtos.InterviewCreateRequest req) {
        return ApiResponse.ok(interviewService.createFromConversation(conversationId, req,
                SecurityUtils.current()));
    }

    // 方法说明：update：更新、同步或初始化对应数据；保持已有业务约束。
    @PatchMapping("/recruiter/interviews/{id}")
    public ApiResponse<Map<String, Object>> update(@PathVariable Long id,
                                                    @RequestBody Dtos.InterviewUpdateRequest req) {
        return ApiResponse.ok(interviewService.update(id, req, SecurityUtils.current()));
    }

    // 方法说明：respond：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/candidate/interviews/{id}/respond")
    public ApiResponse<Map<String, Object>> respond(@PathVariable Long id,
                                                     @RequestBody Dtos.InterviewRespondRequest req) {
        return ApiResponse.ok(interviewService.respond(id, req, SecurityUtils.current()));
    }
}
