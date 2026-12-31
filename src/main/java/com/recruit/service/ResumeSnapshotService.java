/*
 * 文件说明：简历快照服务：把候选人资料与在线简历打包为投递快照，并判断在线简历内容。
 * 主要公开能力：build、resumeJsonMap、hasResumeAttachment、buildAttachment、hasOnlineResumeContent。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.domain.CandidateProfile;
import com.recruit.domain.CandidateResumeVersion;
import com.recruit.domain.FileObject;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ResumeSnapshotService {

    private final ObjectMapper objectMapper;
    private final FileStorageService fileStorageService;

    public ResumeSnapshotService(ObjectMapper objectMapper, FileStorageService fileStorageService) {
        this.objectMapper = objectMapper;
        this.fileStorageService = fileStorageService;
    }

    // 方法说明：build：创建或提交对应业务数据；参数校验和副作用见方法实现。
    public String build(CandidateProfile profile) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("realName", profile.getRealName());
        snapshot.put("currentCity", profile.getCurrentCity());
        snapshot.put("education", profile.getEducation());
        snapshot.put("major", profile.getMajor());
        snapshot.put("workYears", profile.getWorkYears());
        snapshot.put("currentTitle", profile.getCurrentTitle());
        snapshot.put("currentCompany", profile.getCurrentCompany());
        snapshot.put("jobIntent", profile.getJobIntent());
        snapshot.put("skills", parseList(profile.getSkills()));
        snapshot.put("resumeText", profile.getResumeText());
        snapshot.put("resumeFileId", profile.getResumeFileId());
        snapshot.put("resumeFileName", resumeFileName(profile));
        snapshot.put("resume", resumeJsonMap(profile.getResumeJson()));
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (Exception e) {
            return "{}";
        }
    }

    // 方法说明：build：创建或提交对应业务数据；参数校验和副作用见方法实现。
    public String build(CandidateProfile profile, CandidateResumeVersion version) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("realName", profile.getRealName());
        snapshot.put("currentCity", profile.getCurrentCity());
        snapshot.put("education", profile.getEducation());
        snapshot.put("major", profile.getMajor());
        snapshot.put("workYears", profile.getWorkYears());
        snapshot.put("currentTitle", profile.getCurrentTitle());
        snapshot.put("currentCompany", profile.getCurrentCompany());
        snapshot.put("jobIntent", profile.getJobIntent());
        snapshot.put("skills", parseList(profile.getSkills()));
        snapshot.put("resumeVersionId", version.getId());
        snapshot.put("resumeVersionName", version.getName());
        snapshot.put("resumeFileId", version.getFileId());
        snapshot.put("resumeFileName", resumeFileName(version));
        snapshot.put("resume", resumeJsonMap(version.getStructuredJson()));
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (Exception e) {
            return "{}";
        }
    }

    // 方法说明：resumeJsonMap：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> resumeJsonMap(String json) {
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

    // 方法说明：hasResumeAttachment：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public boolean hasResumeAttachment(CandidateResumeVersion version) {
        return version != null && version.getFileId() != null;
    }

    // 方法说明：buildAttachment：创建或提交对应业务数据；参数校验和副作用见方法实现。
    public String buildAttachment(CandidateResumeVersion version) {
        if (version == null || version.getFileId() == null) {
            return "{}";
        }
        FileObject file = fileStorageService.findOrThrow(version.getFileId());
        Map<String, Object> attachment = new LinkedHashMap<>();
        attachment.put("fileId", file.getId());
        attachment.put("fileName", file.getOriginalName());
        attachment.put("fileType", file.getFileType());
        attachment.put("mimeType", file.getMimeType());
        attachment.put("sizeBytes", file.getSizeBytes());
        attachment.put("resumeVersionId", version.getId());
        attachment.put("resumeVersionName", version.getName());
        attachment.put("resumeTitle", resumeJsonMap(version.getStructuredJson()).get("title"));
        try {
            return objectMapper.writeValueAsString(attachment);
        } catch (Exception e) {
            return "{}";
        }
    }

    // 方法说明：hasOnlineResumeContent：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public boolean hasOnlineResumeContent(CandidateResumeVersion version) {
        if (version == null) {
            return false;
        }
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

    private String resumeFileName(CandidateResumeVersion version) {
        if (version == null || version.getFileId() == null) {
            return null;
        }
        try {
            FileObject file = fileStorageService.findOrThrow(version.getFileId());
            return file.getOriginalName();
        } catch (Exception e) {
            return null;
        }
    }

    // 方法说明：hasResumeAttachment：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public boolean hasResumeAttachment(CandidateProfile profile) {
        return profile != null && profile.getResumeFileId() != null;
    }

    // 方法说明：buildAttachment：创建或提交对应业务数据；参数校验和副作用见方法实现。
    public String buildAttachment(CandidateProfile profile) {
        if (profile == null || profile.getResumeFileId() == null) {
            return "{}";
        }
        FileObject file = fileStorageService.findOrThrow(profile.getResumeFileId());
        Map<String, Object> attachment = new LinkedHashMap<>();
        attachment.put("fileId", file.getId());
        attachment.put("fileName", file.getOriginalName());
        attachment.put("fileType", file.getFileType());
        attachment.put("mimeType", file.getMimeType());
        attachment.put("sizeBytes", file.getSizeBytes());
        attachment.put("resumeTitle", hasOnlineResumeContent(profile)
                ? resumeJsonMap(profile.getResumeJson()).get("title") : null);
        try {
            return objectMapper.writeValueAsString(attachment);
        } catch (Exception e) {
            return "{}";
        }
    }

    // 方法说明：hasOnlineResumeContent：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public boolean hasOnlineResumeContent(CandidateProfile profile) {
        if (profile == null) {
            return false;
        }
        if (profile.getResumeText() != null && !profile.getResumeText().isBlank()) {
            return true;
        }
        Map<String, Object> doc = resumeJsonMap(profile.getResumeJson());
        if (doc.get("title") instanceof String title && !title.isBlank()) {
            return true;
        }
        if (doc.get("selfEvaluation") instanceof String self && !self.isBlank()) {
            return true;
        }
        return doc.get("education") instanceof List<?> education && !education.isEmpty()
                || doc.get("experience") instanceof List<?> experience && !experience.isEmpty()
                || doc.get("projects") instanceof List<?> projects && !projects.isEmpty();
    }

    private String resumeFileName(CandidateProfile profile) {
        if (profile.getResumeFileName() != null) {
            return profile.getResumeFileName();
        }
        if (profile.getResumeFileId() == null) {
            return null;
        }
        try {
            FileObject file = fileStorageService.findOrThrow(profile.getResumeFileId());
            return file.getOriginalName();
        } catch (Exception e) {
            return null;
        }
    }

    private List<String> parseList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (Exception e) {
            return List.of();
        }
    }
}
