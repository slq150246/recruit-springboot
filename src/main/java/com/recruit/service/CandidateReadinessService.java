/*
 * 文件说明：求职者资料完整度与投递资格判定，汇总缺失项供前端提示。
 * 主要公开能力：ready、readiness。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.domain.CandidatePreference;
import com.recruit.domain.CandidateProfile;
import com.recruit.domain.CandidateResumeVersion;
import com.recruit.mapper.CandidateResumeVersionMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CandidateReadinessService {

    private final CandidateResumeVersionMapper versionMapper;
    private final ResumeSnapshotService resumeSnapshotService;
    private final ObjectMapper objectMapper;

    public CandidateReadinessService(CandidateResumeVersionMapper versionMapper,
                                     ResumeSnapshotService resumeSnapshotService,
                                     ObjectMapper objectMapper) {
        this.versionMapper = versionMapper;
        this.resumeSnapshotService = resumeSnapshotService;
        this.objectMapper = objectMapper;
    }

    // 方法说明：ready：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public boolean ready(CandidateProfile profile, CandidatePreference preference) {
        return Boolean.TRUE.equals(readiness(profile, preference).get("ready"));
    }

    // 方法说明：readiness：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> readiness(CandidateProfile profile, CandidatePreference preference) {
        List<String> missing = new ArrayList<>();
        boolean profileReady = profile != null
                && notBlank(profile.getRealName())
                && notBlank(profile.getCurrentCity())
                && notBlank(profile.getEducation())
                && profile.getWorkYears() != null
                && notBlank(profile.getCurrentTitle())
                && notBlank(profile.getJobIntent())
                && !parseList(profile.getSkills()).isEmpty();
        if (!profileReady) {
            missing.add("个人基本资料（姓名、城市、学历、工作年限、当前职位、求职意向、技能）");
        }

        boolean resumeReady = false;
        if (profile != null) {
            CandidateResumeVersion version = versionMapper.findDefault(profile.getId());
            resumeReady = version != null && resumeSnapshotService.hasOnlineResumeContent(version);
        }
        if (!resumeReady) {
            missing.add("在线简历（至少填写自我评价、教育经历、工作经历、项目经历或证书中的一项）");
        }

        boolean preferencesReady = preference != null
                && !parseList(preference.getCities()).isEmpty()
                && !parseList(preference.getExpectedTitles()).isEmpty()
                && !parseList(preference.getExpectedIndustries()).isEmpty();
        if (!preferencesReady) {
            missing.add("求职偏好（期望城市、期望岗位、期望行业）");
        }

        boolean ready = profileReady && resumeReady && preferencesReady;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ready", ready);
        result.put("profileReady", profileReady);
        result.put("resumeReady", resumeReady);
        result.put("preferencesReady", preferencesReady);
        result.put("missing", missing);
        result.put("message", ready ? "资料已完善，可以投递并开启个性化推荐"
                : "请先完善：" + String.join("；", missing));
        return result;
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private List<String> parseList(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        try {
            List<String> list = objectMapper.readValue(raw, new TypeReference<>() {
            });
            return list == null ? List.of() : list.stream().filter(this::notBlank).toList();
        } catch (Exception e) {
            return List.of();
        }
    }
}
