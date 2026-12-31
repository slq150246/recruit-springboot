/*
 * 文件说明：本地文件存储服务：校验大小和用途、按日期/UUID 写入磁盘、记录 SHA-256 与 file_object、做权限读取。
 * 主要公开能力：init、store、findOrThrow、findOwnedOrThrow、load、deleteResumeFilesByOwner、deleteFile、loadGranted、readBytes。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.common.BizException;
import com.recruit.domain.FileObject;
import com.recruit.mapper.FileMapper;
import com.recruit.security.AuthUser;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
public class FileStorageService {

    private static final Set<String> ALLOWED_PURPOSES = Set.of("RESUME", "AVATAR", "LOGO", "EVIDENCE",
            "COMPANY_LICENSE", "COMPANY_AUTHORIZATION", "OTHER");

    private final FileMapper fileMapper;
    private final Path root;
    private final long maxFileSize;

    public FileStorageService(FileMapper fileMapper,
                              @Value("${app.storage.windows-root}") String windowsRoot,
                              @Value("${app.storage.linux-root}") String linuxRoot,
                              @Value("${app.storage.max-file-size-bytes:20971520}") long maxFileSize) {
        this.fileMapper = fileMapper;
        boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
        this.root = Paths.get(windows ? windowsRoot : linuxRoot).toAbsolutePath().normalize();
        this.maxFileSize = maxFileSize;
    }

    // 方法说明：init：更新、同步或初始化对应数据；保持已有业务约束。
    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(root);
            log.info("File storage root: {}", root);
        } catch (IOException e) {
            log.error("Cannot create file storage root {}", root, e);
        }
    }

    // 方法说明：store：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public FileObject store(MultipartFile file, String purpose, AuthUser user) {
        if (file == null || file.isEmpty()) {
            throw BizException.badRequest("上传文件为空");
        }
        if (file.getSize() > maxFileSize) {
            throw BizException.badRequest("文件超过大小限制");
        }
        String normalizedPurpose = purpose == null ? "OTHER" : purpose.trim().toUpperCase();
        if (!ALLOWED_PURPOSES.contains(normalizedPurpose)) {
            throw BizException.badRequest("不支持的文件用途");
        }
        String originalName = file.getOriginalFilename();
        String extension = StringUtils.getFilenameExtension(originalName);
        extension = extension == null ? "bin" : extension.replaceAll("[^a-zA-Z0-9]", "").toLowerCase();
        if (extension.isBlank() || extension.length() > 10) {
            extension = "bin";
        }
        String datePath = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"));
        String relativePath = normalizedPurpose.toLowerCase() + "/" + datePath + "/" + UUID.randomUUID() + "." + extension;
        Path target = root.resolve(relativePath).normalize();
        if (!target.startsWith(root)) {
            throw BizException.badRequest("非法文件路径");
        }
        try {
            Files.createDirectories(target.getParent());
            byte[] bytes = file.getBytes();
            file.transferTo(target.toFile());
            String sha256 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            FileObject fileObject = new FileObject();
            fileObject.setOwnerUserId(user.userId());
            fileObject.setPurpose(normalizedPurpose);
            fileObject.setOriginalName(originalName);
            fileObject.setStoragePath(relativePath);
            fileObject.setFileType(detectFileType(file.getContentType()));
            fileObject.setMimeType(file.getContentType());
            fileObject.setSizeBytes(file.getSize());
            fileObject.setSha256(sha256);
            fileObject.setAccessLevel("PUBLIC".equals(normalizedPurpose) ? "PUBLIC" : "PRIVATE");
            fileObject.setStatus("ACTIVE");
            fileMapper.insertFile(fileObject);
            return fileObject;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("File store failed: {}", relativePath, e);
            throw new BizException(500, 50001, "文件保存失败");
        }
    }

    // 方法说明：findOrThrow：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public FileObject findOrThrow(Long fileId) {
        FileObject file = fileMapper.findFileById(fileId);
        if (file == null) {
            throw BizException.notFound("文件不存在");
        }
        return file;
    }

    // 方法说明：findOwnedOrThrow：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public FileObject findOwnedOrThrow(Long fileId, AuthUser user) {
        FileObject file = findOrThrow(fileId);
        if (!"ADMIN".equals(user.role()) && !user.userId().equals(file.getOwnerUserId())) {
            throw BizException.forbidden("无权访问该文件");
        }
        return file;
    }

    // 方法说明：load：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public Resource load(Long fileId, AuthUser user) {
        FileObject file = findOrThrow(fileId);
        boolean allowed = "PUBLIC".equals(file.getAccessLevel())
                || "ADMIN".equals(user.role())
                || user.userId().equals(file.getOwnerUserId());
        if (!allowed) {
            throw BizException.forbidden("无权访问该文件");
        }
        return resourceOf(file);
    }

    // 方法说明：deleteResumeFilesByOwner：删除、撤销或清理对应数据；注意关联数据和权限约束。
    public void deleteResumeFilesByOwner(Long ownerUserId) {
        for (FileObject file : fileMapper.listResumeFilesByOwner(ownerUserId)) {
            try {
                Path path = root.resolve(file.getStoragePath()).normalize();
                if (path.startsWith(root)) {
                    Files.deleteIfExists(path);
                }
            } catch (Exception e) {
                log.warn("Resume file delete failed for {}: {}", file.getId(), e.getMessage());
            }
            fileMapper.deleteFile(file.getId());
        }
    }

    // 方法说明：deleteFile：删除、撤销或清理对应数据；注意关联数据和权限约束。
    public void deleteFile(Long fileId) {
        FileObject file = fileMapper.findFileById(fileId);
        if (file == null) {
            return;
        }
        try {
            Path path = root.resolve(file.getStoragePath()).normalize();
            if (path.startsWith(root)) {
                Files.deleteIfExists(path);
            }
        } catch (Exception e) {
            log.warn("File delete failed for {}: {}", fileId, e.getMessage());
        }
        fileMapper.deleteFile(fileId);
    }

    // 方法说明：loadGranted：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public Resource loadGranted(Long fileId) {
        return resourceOf(findOrThrow(fileId));
    }

    private Resource resourceOf(FileObject file) {
        Path path = root.resolve(file.getStoragePath()).normalize();
        if (!path.startsWith(root) || !Files.exists(path)) {
            throw BizException.notFound("文件不存在");
        }
        return new FileSystemResource(path);
    }

    // 方法说明：readBytes：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public byte[] readBytes(FileObject file) {
        if (file == null || file.getStoragePath() == null) {
            throw BizException.notFound("文件不存在");
        }
        Path path = root.resolve(file.getStoragePath()).normalize();
        if (!path.startsWith(root) || !Files.exists(path)) {
            throw BizException.notFound("文件不存在");
        }
        try {
            return Files.readAllBytes(path);
        } catch (IOException e) {
            throw new BizException(500, 50001, "文件读取失败");
        }
    }

    private String detectFileType(String mime) {
        if (mime == null) {
            return "OTHER";
        }
        if (mime.startsWith("image/")) {
            return "IMAGE";
        }
        if (mime.startsWith("text/")) {
            return "TEXT";
        }
        if (mime.contains("pdf") || mime.contains("word") || mime.contains("officedocument") || mime.contains("excel")) {
            return "DOCUMENT";
        }
        return "OTHER";
    }
}
