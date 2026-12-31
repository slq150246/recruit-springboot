/*
 * 文件说明：文件接口：鉴权上传和内容下载。
 * 主要公开能力：upload、content。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.controller;

import com.recruit.common.ApiResponse;
import com.recruit.domain.FileObject;
import com.recruit.security.SecurityUtils;
import com.recruit.service.FileStorageService;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/files")
public class FileController {

    private final FileStorageService fileStorageService;

    public FileController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    // 方法说明：upload：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @PostMapping
    public ApiResponse<Map<String, Object>> upload(@RequestParam("file") MultipartFile file,
                                                    @RequestParam(defaultValue = "OTHER") String purpose) {
        FileObject stored = fileStorageService.store(file, purpose, SecurityUtils.current());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("fileId", stored.getId());
        result.put("originalName", stored.getOriginalName());
        result.put("purpose", stored.getPurpose());
        result.put("fileType", stored.getFileType());
        result.put("sizeBytes", stored.getSizeBytes());
        return ApiResponse.ok(result);
    }

    // 方法说明：content：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @GetMapping("/{fileId}/content")
    public ResponseEntity<Resource> content(@PathVariable Long fileId) {
        FileObject file = fileStorageService.findOrThrow(fileId);
        Resource resource = fileStorageService.load(fileId, SecurityUtils.current());
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(file.getMimeType() == null ? "application/octet-stream" : file.getMimeType());
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        String name = file.getOriginalName() == null ? "file" : file.getOriginalName();
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(name, StandardCharsets.UTF_8).build().toString())
                .body(resource);
    }
}
