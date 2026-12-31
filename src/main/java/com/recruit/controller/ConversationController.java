/*
 * 文件说明：会话接口：会话列表与消息、发送文本/在线简历/附件、索取简历和附件下载。
 * 主要公开能力：list、messages、sendOnlineResume、sendResumeAttachment、requestResumeAttachment、downloadResumeAttachment、send。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.controller;

import com.recruit.common.ApiResponse;
import com.recruit.dto.Dtos;
import com.recruit.security.SecurityUtils;
import com.recruit.service.ConversationService;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/conversations")
public class ConversationController {

    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    // 方法说明：list：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list() {
        return ApiResponse.ok(conversationService.list(SecurityUtils.current()));
    }

    // 方法说明：messages：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/{id}/messages")
    public ApiResponse<List<Map<String, Object>>> messages(@PathVariable Long id) {
        return ApiResponse.ok(conversationService.messages(id, SecurityUtils.current()));
    }

    // 方法说明：发送在线简历消息并更新会话和通知。
    @PostMapping("/{id}/resume")
    public ApiResponse<Map<String, Object>> sendOnlineResume(@PathVariable Long id,
                                                             @RequestBody(required = false) Dtos.ResumeSendRequest req) {
        return ApiResponse.ok(conversationService.sendOnlineResume(id,
                req == null ? null : req.versionId(), SecurityUtils.current()));
    }

    // 方法说明：发送附件简历消息并更新会话和通知。
    @PostMapping("/{id}/resume-attachment")
    public ApiResponse<Map<String, Object>> sendResumeAttachment(@PathVariable Long id,
                                                                 @RequestBody(required = false) Dtos.ResumeSendRequest req) {
        return ApiResponse.ok(conversationService.sendResumeAttachment(id,
                req == null ? null : req.versionId(), SecurityUtils.current()));
    }

    // 方法说明：招聘者索取附件简历：校验权限并写入索取消息。
    @PostMapping("/{id}/resume-request")
    public ApiResponse<Map<String, Object>> requestResumeAttachment(@PathVariable Long id,
                                                                    @RequestBody(required = false) Dtos.MessageRequest req) {
        return ApiResponse.ok(conversationService.requestResumeAttachment(id,
                req == null ? null : req.content(), SecurityUtils.current()));
    }

    // 方法说明：downloadResumeAttachment：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/{id}/resumes/{messageId}/content")
    public ResponseEntity<Resource> downloadResumeAttachment(@PathVariable Long id,
                                                              @PathVariable Long messageId) {
        ConversationService.AttachmentDownload download =
                conversationService.downloadResumeAttachment(id, messageId, SecurityUtils.current());
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(download.mimeType() == null
                    ? MediaType.APPLICATION_OCTET_STREAM_VALUE : download.mimeType());
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(download.fileName(), StandardCharsets.UTF_8).build().toString())
                .contentType(mediaType)
                .body(download.resource());
    }

    // 方法说明：发送消息：写入消息、更新会话/通知，并维护相关活跃时间。
    @PostMapping("/{id}/messages")
    public ApiResponse<Map<String, Object>> send(@PathVariable Long id,
                                                  @RequestBody Dtos.MessageRequest req) {
        return ApiResponse.ok(conversationService.send(id, req == null ? null : req.content(),
                SecurityUtils.current()));
    }
}
