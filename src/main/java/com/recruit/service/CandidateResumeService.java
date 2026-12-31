/*
 * 文件说明：候选人简历版本服务：默认版本、结构化简历、附件、版本增删改、完整性计算和默认简历同步。
 * 主要公开能力：list、create、rename、updateAttachment、setDefault、delete、document、saveDocument、ensureDefault、resolveVersion、syncDefaultFromProfile、versionView、documentView。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.common.BizException;
import com.recruit.domain.CandidateProfile;
import com.recruit.domain.CandidateResumeVersion;
import com.recruit.domain.FileObject;
import com.recruit.dto.Dtos;
import com.recruit.mapper.CandidateResumeVersionMapper;
import com.recruit.mapper.UserMapper;
import com.recruit.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class CandidateResumeService {

    private final CandidateResumeVersionMapper versionMapper;
    private final UserMapper userMapper;
    private final FileStorageService fileStorageService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public CandidateResumeService(CandidateResumeVersionMapper versionMapper, UserMapper userMapper,
                                  FileStorageService fileStorageService, AuditService auditService,
                                  ObjectMapper objectMapper) {
        this.versionMapper = versionMapper;
        this.userMapper = userMapper;
        this.fileStorageService = fileStorageService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    // 方法说明：list：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public List<Map<String, Object>> list(AuthUser user) {
        CandidateProfile profile = requireProfile(user);
        ensureDefault(profile);
        return versionMapper.listByCandidate(profile.getId()).stream().map(this::versionView).toList();
    }

    // 方法说明：create：创建或提交对应业务数据；参数校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> create(AuthUser user, Dtos.ResumeVersionCreateRequest req) {
        CandidateProfile profile = requireProfile(user);
        ensureDefault(profile);
        if (req == null || req.name() == null || req.name().isBlank()) {
            throw BizException.badRequest("请填写简历版本名称");
        }
        CandidateResumeVersion source = req.copyFromVersionId() == null
                ? null : requireVersion(profile.getId(), req.copyFromVersionId());
        CandidateResumeVersion version = new CandidateResumeVersion();
        version.setCandidateId(profile.getId());
        version.setName(truncate(req.name(), 100));
        version.setStructuredJson(source == null ? null : source.getStructuredJson());
        version.setResumeText(source == null ? null : source.getResumeText());
        version.setFileId(source == null ? null : source.getFileId());
        version.setIsDefault(false);
        versionMapper.insert(version);
        auditService.log(user.userId(), user.role(), "RESUME_VERSION_CREATE", "CANDIDATE", profile.getId(),
                Map.of("versionId", version.getId()));
        return versionView(version);
    }

    // 方法说明：rename：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> rename(AuthUser user, Long versionId, Dtos.ResumeVersionRenameRequest req) {
        CandidateProfile profile = requireProfile(user);
        CandidateResumeVersion version = requireVersion(profile.getId(), versionId);
        if (req == null || req.name() == null || req.name().isBlank()) {
            throw BizException.badRequest("请填写简历版本名称");
        }
        version.setName(truncate(req.name(), 100));
        versionMapper.update(version);
        return versionView(version);
    }

    // 方法说明：updateAttachment：更新、同步或初始化对应数据；保持已有业务约束。
    @Transactional
    public Map<String, Object> updateAttachment(AuthUser user, Long versionId,
                                                Dtos.ResumeVersionAttachmentRequest req) {
        CandidateProfile profile = requireProfile(user);
        CandidateResumeVersion version = requireVersion(profile.getId(), versionId);
        Long fileId = req == null ? null : req.fileId();
        if (fileId != null) {
            fileStorageService.findOwnedOrThrow(fileId, user);
        }
        version.setFileId(fileId);
        versionMapper.updateAttachment(version.getId(), profile.getId(), fileId);
        if (Boolean.TRUE.equals(version.getIsDefault())) {
            profile.setResumeFileId(fileId);
            profile.setCompleteness(completeness(profile));
            profile.setLastActiveAt(LocalDateTime.now());
            userMapper.updateCandidateProfile(profile);
        }
        return versionView(requireVersion(profile.getId(), versionId));
    }

    // 方法说明：setDefault：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> setDefault(AuthUser user, Long versionId) {
        CandidateProfile profile = requireProfile(user);
        CandidateResumeVersion version = requireVersion(profile.getId(), versionId);
        versionMapper.clearDefault(profile.getId());
        versionMapper.setDefault(version.getId(), profile.getId());
        syncProfileFromVersion(profile, version);
        return versionView(version);
    }

    // 方法说明：delete：删除、撤销或清理对应数据；注意关联数据和权限约束。
    @Transactional
    public void delete(AuthUser user, Long versionId) {
        CandidateProfile profile = requireProfile(user);
        ensureDefault(profile);
        CandidateResumeVersion version = requireVersion(profile.getId(), versionId);
        List<CandidateResumeVersion> versions = versionMapper.listByCandidate(profile.getId());
        if (versions.size() <= 1) {
            throw BizException.conflict("至少保留一份简历版本");
        }
        if (Boolean.TRUE.equals(version.getIsDefault())) {
            CandidateResumeVersion next = versions.stream()
                    .filter(item -> !Objects.equals(item.getId(), version.getId()))
                    .findFirst().orElse(null);
            if (next != null) {
                versionMapper.clearDefault(profile.getId());
                versionMapper.setDefault(next.getId(), profile.getId());
                syncProfileFromVersion(profile, next);
            }
        }
        versionMapper.deleteByIdAndCandidate(version.getId(), profile.getId());
        auditService.log(user.userId(), user.role(), "RESUME_VERSION_DELETE", "CANDIDATE", profile.getId(),
                Map.of("versionId", versionId));
    }

    // 方法说明：document：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> document(AuthUser user, Long versionId) {
        CandidateProfile profile = requireProfile(user);
        ensureDefault(profile);
        CandidateResumeVersion version = resolveVersion(profile.getId(), versionId);
        Map<String, Object> view = documentView(version);
        view.put("versionId", version.getId());
        view.put("versionName", version.getName());
        view.put("isDefault", Boolean.TRUE.equals(version.getIsDefault()));
        view.put("resumeFileId", version.getFileId());
        view.put("resumeFileName", attachmentName(version.getFileId()));
        view.put("completeness", profile.getCompleteness());
        return view;
    }

    // 方法说明：saveDocument：更新、同步或初始化对应数据；保持已有业务约束。
    @Transactional
    public Map<String, Object> saveDocument(AuthUser user, Long versionId, Dtos.ResumeDocumentRequest req) {
        CandidateProfile profile = requireProfile(user);
        ensureDefault(profile);
        CandidateResumeVersion version = resolveVersion(profile.getId(), versionId);
        if (req == null) {
            throw BizException.badRequest("请求内容为空");
        }
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("title", truncate(req.title(), 100));
        document.put("selfEvaluation", truncate(req.selfEvaluation(), 5000));
        document.put("education", sanitizeItems(req.education(), Set.of(
                "school", "degree", "major", "startDate", "endDate", "fullTime", "description"), 20));
        document.put("experience", sanitizeItems(req.experience(), Set.of(
                "company", "title", "industry", "startDate", "endDate", "current", "description", "achievements"), 30));
        document.put("projects", sanitizeItems(req.projects(), Set.of(
                "name", "role", "startDate", "endDate", "description", "techStack"), 30));
        document.put("certificates", sanitizeItems(req.certificates(), Set.of(
                "name", "issuer", "date", "credential"), 50));
        try {
            version.setStructuredJson(objectMapper.writeValueAsString(document));
        } catch (Exception e) {
            throw BizException.badRequest("在线简历格式错误");
        }
        versionMapper.update(version);
        if (Boolean.TRUE.equals(version.getIsDefault())) {
            profile.setResumeJson(version.getStructuredJson());
            profile.setCompleteness(completeness(profile));
            profile.setLastActiveAt(LocalDateTime.now());
            userMapper.updateCandidateProfile(profile);
        }
        auditService.log(user.userId(), user.role(), "RESUME_VERSION_UPDATE", "CANDIDATE", profile.getId(),
                Map.of("versionId", version.getId()));
        return document(user, version.getId());
    }

    // 方法说明：ensureDefault：更新、同步或初始化对应数据；保持已有业务约束。
    public CandidateResumeVersion ensureDefault(CandidateProfile profile) {
        CandidateResumeVersion existing = versionMapper.findDefault(profile.getId());
        if (existing != null) {
            return existing;
        }
        List<CandidateResumeVersion> versions = versionMapper.listByCandidate(profile.getId());
        if (!versions.isEmpty()) {
            CandidateResumeVersion first = versions.get(0);
            versionMapper.clearDefault(profile.getId());
            versionMapper.setDefault(first.getId(), profile.getId());
            first.setIsDefault(true);
            return first;
        }
        CandidateResumeVersion version = new CandidateResumeVersion();
        version.setCandidateId(profile.getId());
        Map<String, Object> document = resumeJsonMap(profile.getResumeJson());
        String title = document.get("title") instanceof String text && !text.isBlank()
                ? text : "默认简历";
        version.setName(truncate(title, 100));
        version.setStructuredJson(profile.getResumeJson());
        version.setResumeText(profile.getResumeText());
        version.setFileId(profile.getResumeFileId());
        version.setIsDefault(true);
        versionMapper.insert(version);
        return version;
    }

    // 方法说明：resolveVersion：执行校验、解析或业务处理；最终结果和异常路径见方法实现。
    public CandidateResumeVersion resolveVersion(Long candidateId, Long versionId) {
        CandidateResumeVersion version = versionId == null
                ? versionMapper.findDefault(candidateId)
                : versionMapper.findByIdAndCandidate(versionId, candidateId);
        if (version == null) {
            throw BizException.notFound("简历版本不存在");
        }
        return version;
    }

    // 方法说明：syncDefaultFromProfile：更新、同步或初始化对应数据；保持已有业务约束。
    public void syncDefaultFromProfile(CandidateProfile profile) {
        ensureDefault(profile);
        versionMapper.syncDefault(profile.getId(), profile.getResumeJson(), profile.getResumeText(),
                profile.getResumeFileId());
    }

    // 方法说明：versionView：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> versionView(CandidateResumeVersion version) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", version.getId());
        view.put("versionId", version.getId());
        view.put("name", version.getName());
        view.put("title", titleOf(version));
        view.put("isDefault", Boolean.TRUE.equals(version.getIsDefault()));
        view.put("resumeFileId", version.getFileId());
        view.put("resumeFileName", attachmentName(version.getFileId()));
        view.put("hasOnlineContent", hasOnlineContent(version));
        view.put("updatedAt", version.getUpdatedAt());
        return view;
    }

    private boolean hasOnlineContent(CandidateResumeVersion version) {
        if (version.getResumeText() != null && !version.getResumeText().isBlank()) {
            return true;
        }
        Map<String, Object> doc = resumeJsonMap(version.getStructuredJson());
        if (doc.get("selfEvaluation") instanceof String self && !self.isBlank()) {
            return true;
        }
        return doc.get("education") instanceof List<?> education && !education.isEmpty()
                || doc.get("experience") instanceof List<?> experience && !experience.isEmpty()
                || doc.get("projects") instanceof List<?> projects && !projects.isEmpty()
                || doc.get("certificates") instanceof List<?> certificates && !certificates.isEmpty();
    }

    // 方法说明：documentView：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> documentView(CandidateResumeVersion version) {
        Map<String, Object> document = resumeJsonMap(version.getStructuredJson());
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("title", stringOrEmpty(document.get("title")));
        view.put("selfEvaluation", stringOrEmpty(document.get("selfEvaluation")));
        view.put("education", listOrEmpty(document.get("education")));
        view.put("experience", listOrEmpty(document.get("experience")));
        view.put("projects", listOrEmpty(document.get("projects")));
        view.put("certificates", listOrEmpty(document.get("certificates")));
        return view;
    }

    private void syncProfileFromVersion(CandidateProfile profile, CandidateResumeVersion version) {
        profile.setResumeJson(version.getStructuredJson());
        profile.setResumeText(version.getResumeText());
        profile.setResumeFileId(version.getFileId());
        profile.setCompleteness(completeness(profile));
        profile.setLastActiveAt(LocalDateTime.now());
        userMapper.updateCandidateProfile(profile);
    }

    private CandidateResumeVersion requireVersion(Long candidateId, Long versionId) {
        if (versionId == null) {
            throw BizException.badRequest("缺少简历版本编号");
        }
        CandidateResumeVersion version = versionMapper.findByIdAndCandidate(versionId, candidateId);
        if (version == null) {
            throw BizException.notFound("简历版本不存在");
        }
        return version;
    }

    private CandidateProfile requireProfile(AuthUser user) {
        if (user == null || user.candidateId() == null) {
            throw BizException.forbidden("仅求职者可管理在线简历");
        }
        CandidateProfile profile = userMapper.findCandidateByUserId(user.userId());
        if (profile == null) {
            throw BizException.notFound("候选人档案不存在");
        }
        return profile;
    }

    private String attachmentName(Long fileId) {
        if (fileId == null) {
            return null;
        }
        try {
            FileObject file = fileStorageService.findOrThrow(fileId);
            return file.getOriginalName();
        } catch (Exception e) {
            return null;
        }
    }

    private String titleOf(CandidateResumeVersion version) {
        Object title = resumeJsonMap(version.getStructuredJson()).get("title");
        return title == null ? null : String.valueOf(title);
    }

    private Map<String, Object> resumeJsonMap(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }

    private List<?> listOrEmpty(Object value) {
        return value instanceof List<?> list ? list : List.of();
    }

    private String stringOrEmpty(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        String text = value.trim();
        return text.length() > max ? text.substring(0, max) : text;
    }

    private List<Map<String, Object>> sanitizeItems(List<Map<String, Object>> items, Set<String> allowedKeys,
                                                     int maxItems) {
        if (items == null) {
            return List.of();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        int count = 0;
        for (Map<String, Object> item : items) {
            if (item == null || count++ >= maxItems) {
                continue;
            }
            Map<String, Object> clean = new LinkedHashMap<>();
            for (String key : allowedKeys) {
                Object value = item.get(key);
                if (value instanceof Boolean || value instanceof Number) {
                    clean.put(key, value);
                } else if (value != null) {
                    clean.put(key, truncate(value.toString(), 5000));
                }
            }
            result.add(clean);
        }
        return result;
    }

    private int completeness(CandidateProfile p) {
        Map<String, Object> resume = resumeJsonMap(p.getResumeJson());
        int score = 0;
        if (p.getRealName() != null && !p.getRealName().isBlank()) score += 10;
        if (p.getCurrentCity() != null && !p.getCurrentCity().isBlank()) score += 5;
        if (p.getEducation() != null && !p.getEducation().isBlank()) score += 5;
        if (p.getCurrentTitle() != null && !p.getCurrentTitle().isBlank()) score += 10;
        if (p.getJobIntent() != null && !p.getJobIntent().isBlank()) score += 5;
        try {
            if (!objectMapper.readValue(p.getSkills() == null ? "[]" : p.getSkills(), new TypeReference<List<String>>() {
            }).isEmpty()) score += 10;
        } catch (Exception ignored) {
            // count as missing
        }
        if (p.getResumeFileId() != null) score += 5;
        if (resume.get("selfEvaluation") instanceof String text && !text.isBlank()) score += 5;
        if (resume.get("education") instanceof List<?> list && !list.isEmpty()) score += 10;
        if (resume.get("experience") instanceof List<?> list && !list.isEmpty()) score += 20;
        if (resume.get("projects") instanceof List<?> list && !list.isEmpty()) score += 10;
        if (resume.get("certificates") instanceof List<?> list && !list.isEmpty()) score += 5;
        return Math.min(100, score);
    }
}
