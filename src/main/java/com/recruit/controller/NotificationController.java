/*
 * 文件说明：站内通知接口：列表、单条已读和全部已读。
 * 主要公开能力：list、read、readAll。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.controller;

import com.recruit.common.ApiResponse;
import com.recruit.security.SecurityUtils;
import com.recruit.service.NotificationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    // 方法说明：list：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    @GetMapping
    public ApiResponse<Map<String, Object>> list() {
        return ApiResponse.ok(notificationService.list(SecurityUtils.current()));
    }

    // 方法说明：read：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/{id}/read")
    public ApiResponse<Map<String, Object>> read(@PathVariable Long id) {
        notificationService.markRead(id, SecurityUtils.current());
        return ApiResponse.ok(Map.of("read", true));
    }

    // 方法说明：readAll：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping("/read-all")
    public ApiResponse<Map<String, Object>> readAll() {
        notificationService.markAllRead(SecurityUtils.current());
        return ApiResponse.ok(Map.of("readAll", true));
    }
}
