/*
 * 文件说明：人才库搜索服务：MySQL 候选人检索、岗位核心相关性、规则匹配、学历最低筛选、活跃度衰减、邀请/收藏/标签。
 * 主要公开能力：search、detail、setFavorite、saveMark、invite、inviteBatch。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.common.BizException;
import com.recruit.domain.CandidatePreference;
import com.recruit.domain.CandidateProfile;
import com.recruit.domain.Company;
import com.recruit.domain.Job;
import com.recruit.domain.Conversation;
import com.recruit.domain.RecruiterCandidateMark;
import com.recruit.mapper.CandidateSearchMapper;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.JobMapper;
import com.recruit.mapper.RecruiterCandidateMarkMapper;
import com.recruit.mapper.UserMapper;
import com.recruit.security.AuthUser;
import com.recruit.service.ConversationService;
import com.recruit.util.ActivityDecay;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Service
public class CandidateSearchService {

    private final CandidateSearchMapper candidateSearchMapper;
    private final RecruiterCandidateMarkMapper markMapper;
    private final JobMapper jobMapper;
    private final CompanyMapper companyMapper;
    private final UserMapper userMapper;
    private final JobMatchingService jobMatchingService;
    private final ConversationService conversationService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final JobAccessService jobAccessService;

    public CandidateSearchService(CandidateSearchMapper candidateSearchMapper,
                                  RecruiterCandidateMarkMapper markMapper, JobMapper jobMapper,
                                  CompanyMapper companyMapper, UserMapper userMapper,
                                  JobMatchingService jobMatchingService,
                                  ConversationService conversationService, AuditService auditService,
                                  ObjectMapper objectMapper, JobAccessService jobAccessService) {
        this.candidateSearchMapper = candidateSearchMapper;
        this.markMapper = markMapper;
        this.jobMapper = jobMapper;
        this.companyMapper = companyMapper;
        this.userMapper = userMapper;
        this.jobMatchingService = jobMatchingService;
        this.conversationService = conversationService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.jobAccessService = jobAccessService;
    }

    // 方法说明：搜索入口：按当前查询条件召回、过滤、排序并返回分页结果。
    public Map<String, Object> search(AuthUser user, String keyword, String city, Double minWorkYears,
                                      Double maxWorkYears, String education, String skill,
                                      boolean onlyFavorites, Long jobId, String sort, int page, int size) {
        requireRecruiter(user);
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 50);
        String normalizedKeyword = trimToNull(keyword);
        String normalizedCity = trimToNull(city);
        String normalizedEducation = trimToNull(education);
        if (normalizedEducation != null) {
            String canonicalEducation = com.recruit.util.LocationNormalizer.normalizeEducation(normalizedEducation);
            if (canonicalEducation != null) {
                normalizedEducation = canonicalEducation;
            }
        }
        String normalizedSkill = trimToNull(skill);
        if (minWorkYears != null && minWorkYears < 0) {
            throw BizException.badRequest("最低工作年限不能小于 0");
        }
        if (maxWorkYears != null && maxWorkYears < 0) {
            throw BizException.badRequest("最高工作年限不能小于 0");
        }
        if (minWorkYears != null && maxWorkYears != null && minWorkYears > maxWorkYears) {
            throw BizException.badRequest("最低工作年限不能大于最高工作年限");
        }
        long total = candidateSearchMapper.countCandidates(normalizedKeyword, normalizedCity,
                minWorkYears, maxWorkYears, normalizedEducation, normalizedSkill, user.companyId(), onlyFavorites);
        MatchContext matchContext = matchContext(user, jobId);
        boolean jobLinked = matchContext != null;

        if (jobLinked) {
            // Candidate pool currently uses MySQL; for MVP we score a bounded set in memory.
            List<Map<String, Object>> rows = candidateSearchMapper.searchCandidates(normalizedKeyword, normalizedCity,
                    minWorkYears, maxWorkYears, normalizedEducation, normalizedSkill, user.companyId(), onlyFavorites,
                    0, 500);
            List<Map<String, Object>> all = new ArrayList<>();
            for (Map<String, Object> row : rows) {
                Map<String, Object> view = toView(row, false);
                if (!candidateRecommendable(view)) {
                    continue;
                }
                attachMatch(view, matchContext);
                applyCandidateActivity(view);
                all.add(view);
            }
            all.removeIf(item -> !Boolean.TRUE.equals(item.get("coreRelevant")));
            if ("match".equalsIgnoreCase(sort)) {
                all.sort(Comparator
                        .comparing((Map<String, Object> item) -> matchScore(item), Comparator.reverseOrder())
                        .thenComparing(item -> String.valueOf(item.get("lastActiveAt")), Comparator.reverseOrder()));
            } else {
                all.sort(Comparator.comparing(
                        (Map<String, Object> item) -> String.valueOf(item.get("lastActiveAt")), Comparator.reverseOrder()));
            }
            total = all.size();
            int from = Math.min((safePage - 1) * safeSize, all.size());
            int to = Math.min(from + safeSize, all.size());
            return pageResult(new ArrayList<>(all.subList(from, to)), total, safePage, safeSize);
        }

        List<Map<String, Object>> rows = candidateSearchMapper.searchCandidates(normalizedKeyword, normalizedCity,
                minWorkYears, maxWorkYears, normalizedEducation, normalizedSkill, user.companyId(), onlyFavorites,
                (safePage - 1) * safeSize, safeSize);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> view = toView(row, false);
            if (matchContext != null) {
                attachMatch(view, matchContext);
            }
            items.add(view);
        }
        return pageResult(items, total, safePage, safeSize);
    }

    // 方法说明：detail：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> detail(AuthUser user, Long candidateId, Long jobId) {
        requireRecruiter(user);
        Map<String, Object> candidate = candidateSearchMapper.findSearchableCandidate(candidateId, user.companyId());
        if (candidate == null) {
            throw BizException.notFound("候选人不存在或未授权招聘者搜索");
        }
        Map<String, Object> view = toView(candidate, true);
        if (jobId != null && !candidateRecommendable(view)) {
            throw BizException.notFound("候选人长期未活跃，当前不参与推荐");
        }
        MatchContext matchContext = matchContext(user, jobId);
        if (matchContext != null) {
            attachMatch(view, matchContext);
            applyCandidateActivity(view);
        }
        view.put("invitedConversations", conversationService.listByCandidateAndCompany(candidateId, user.companyId()));
        return view;
    }

    private Map<String, Object> pageResult(List<Map<String, Object>> items, long total, int page, int size) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("total", total);
        result.put("page", page);
        result.put("size", size);
        return result;
    }

    private MatchContext matchContext(AuthUser user, Long jobId) {
        if (jobId == null) {
            return null;
        }
        Job job = jobMapper.findJobById(jobId);
        if (job == null) {
            throw BizException.notFound("岗位不存在");
        }
        jobAccessService.requireAccess(user, job);
        Company company = companyMapper.findCompanyById(user.companyId());
        if (company == null) {
            throw BizException.forbidden("招聘者未绑定企业");
        }
        return new MatchContext(job, company);
    }

    private void attachMatch(Map<String, Object> view, MatchContext context) {
        Long candidateId = asLong(view.get("candidateId"));
        if (candidateId == null) {
            return;
        }
        CandidateProfile profile = userMapper.findCandidateById(candidateId);
        if (profile == null) {
            return;
        }
        CandidatePreference preference = userMapper.findPreferenceByCandidateId(candidateId);
        Map<String, Object> match = jobMatchingService.ruleMatchForJob(context.job(), context.company(),
                profile, preference);
        view.put("match", match);
        view.put("matchScore", match.get("score"));
        view.put("matchSource", match.get("source"));
        view.put("matchReasons", match.get("reasons"));
        view.put("ruleScore", match.get("ruleScore"));
        if (match.get("aiScore") != null) {
            view.put("aiScore", match.get("aiScore"));
        }
        view.put("matchReasonText", joinReasons(match.get("reasons")));
        view.put("coreRelevant", jobMatchingService.hasCoreRelevance(context.job(), profile, preference));
    }

    private boolean candidateRecommendable(Map<String, Object> view) {
        ActivityDecay.Result activity = ActivityDecay.evaluate(asDateTime(view.get("lastActiveAt")), LocalDateTime.now());
        return !activity.hidden();
    }

    private void applyCandidateActivity(Map<String, Object> view) {
        ActivityDecay.Result activity = ActivityDecay.evaluate(asDateTime(view.get("lastActiveAt")), LocalDateTime.now());
        if (activity.hidden() || activity.factor() >= 1.0) {
            return;
        }
        int score = matchScore(view);
        int adjusted = (int) Math.round(score * activity.factor());
        view.put("matchScore", adjusted);
        Object matchValue = view.get("match");
        if (matchValue instanceof Map<?, ?> rawMatch) {
            @SuppressWarnings("unchecked")
            Map<String, Object> match = (Map<String, Object>) rawMatch;
            List<String> reasons = new ArrayList<>();
            if (match.get("reasons") instanceof List<?> values) {
                values.stream().map(String::valueOf).forEach(reasons::add);
            }
            reasons.add(0, "候选人 " + activity.days() + " 天未活跃");
            if (reasons.size() > 3) {
                reasons = new ArrayList<>(reasons.subList(0, 3));
            }
            match.put("score", adjusted);
            match.put("reasons", reasons);
            view.put("matchReasons", reasons);
            view.put("matchReasonText", joinReasons(reasons));
        }
    }

    private LocalDateTime asDateTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDateTime time) {
            return time;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        String text = value.toString();
        try {
            return LocalDateTime.parse(text);
        } catch (Exception ignored) {
            try {
                return Timestamp.valueOf(text).toLocalDateTime();
            } catch (Exception ignoredAgain) {
                return null;
            }
        }
    }

    private int matchScore(Map<String, Object> item) {
        Object value = item.get("matchScore");
        return value instanceof Number n ? n.intValue() : 0;
    }

    private String joinReasons(Object value) {
        if (!(value instanceof List<?> list)) {
            return "";
        }
        return list.stream().map(String::valueOf).reduce((a, b) -> a + " · " + b).orElse("");
    }

    private Long asLong(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        return value == null ? null : Long.valueOf(String.valueOf(value));
    }

    // 方法说明：setFavorite：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> setFavorite(AuthUser user, Long candidateId, boolean favorite) {
        requireRecruiter(user);
        requireSearchableCandidate(user, candidateId);
        RecruiterCandidateMark mark = markMapper.findMark(user.companyId(), candidateId);
        if (mark == null) {
            mark = new RecruiterCandidateMark();
            mark.setCompanyId(user.companyId());
            mark.setCandidateId(candidateId);
        }
        mark.setFavorite(favorite);
        mark.setUpdatedByUserId(user.userId());
        markMapper.upsertMark(mark);
        return markView(candidateId, favorite, mark.getTags(), mark.getNote());
    }

    // 方法说明：saveMark：更新、同步或初始化对应数据；保持已有业务约束。
    public Map<String, Object> saveMark(AuthUser user, Long candidateId, Boolean favorite,
                                        List<String> tags, String note) {
        requireRecruiter(user);
        requireSearchableCandidate(user, candidateId);
        RecruiterCandidateMark mark = markMapper.findMark(user.companyId(), candidateId);
        if (mark == null) {
            mark = new RecruiterCandidateMark();
            mark.setCompanyId(user.companyId());
            mark.setCandidateId(candidateId);
            mark.setFavorite(false);
        }
        if (favorite != null) {
            mark.setFavorite(favorite);
        }
        if (tags != null) {
            List<String> cleaned = tags.stream().filter(t -> t != null && !t.isBlank())
                    .map(String::trim).distinct().limit(20).toList();
            mark.setTags(writeTags(cleaned));
        }
        if (note != null) {
            String text = note.trim();
            if (text.length() > 1000) {
                throw BizException.badRequest("候选人备注不能超过 1000 字");
            }
            mark.setNote(text.isEmpty() ? null : text);
        }
        mark.setUpdatedByUserId(user.userId());
        markMapper.upsertMark(mark);
        return markView(candidateId, Boolean.TRUE.equals(mark.getFavorite()), mark.getTags(), mark.getNote());
    }

    private void requireSearchableCandidate(AuthUser user, Long candidateId) {
        Map<String, Object> candidate = candidateSearchMapper.findSearchableCandidate(candidateId, user.companyId());
        if (candidate == null) {
            throw BizException.notFound("候选人不存在或未授权招聘者搜索");
        }
    }

    private Map<String, Object> markView(Long candidateId, boolean favorite, String tags, String note) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("candidateId", candidateId);
        result.put("favorited", favorite);
        result.put("tags", parseSkills(tags));
        result.put("note", note);
        return result;
    }

    private String writeTags(List<String> tags) {
        try {
            return objectMapper.writeValueAsString(tags);
        } catch (Exception e) {
            throw new IllegalStateException("无法保存候选人标签", e);
        }
    }

    // 方法说明：invite：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> invite(AuthUser user, Long candidateId, Long jobId, String message) {
        requireRecruiter(user);
        if (jobId == null) {
            throw BizException.badRequest("请选择要邀请投递的岗位");
        }
        Map<String, Object> candidate = candidateSearchMapper.findSearchableCandidate(candidateId, user.companyId());
        if (candidate == null) {
            throw BizException.notFound("候选人不存在或未授权招聘者搜索");
        }
        Job job = jobMapper.findJobById(jobId);
        if (job == null) {
            throw BizException.notFound("岗位不存在");
        }
        jobAccessService.requireAccess(user, job);
        if (!"PUBLISHED".equals(job.getLifecycleStatus()) || !"NORMAL".equals(job.getModerationStatus())) {
            throw BizException.conflict("只能邀请候选人投递在招中的岗位");
        }
        Conversation existing = conversationService.findConversation(jobId, candidateId);
        if (existing != null) {
            Map<String, Object> existingResult = new LinkedHashMap<>();
            existingResult.put("conversationId", existing.getId());
            existingResult.put("jobId", jobId);
            existingResult.put("jobTitle", job.getTitle());
            existingResult.put("alreadyInvited", true);
            existingResult.put("message", "该岗位已与候选人建立会话，请直接在消息中心继续聊天");
            return existingResult;
        }
        String text = trimToNull(message);
        if (text == null) {
            text = "您好，看到您的背景与我们的岗位比较匹配，方便进一步沟通吗？";
        }
        if (text.length() > 500) {
            throw BizException.badRequest("邀请消息不能超过 500 字");
        }
        Conversation conversation = conversationService.ensureConversation(jobId, candidateId, job.getRecruiterId());
        String invitedText = "【应聘岗位：" + job.getTitle() + "】" + text;
        Map<String, Object> sent = conversationService.send(conversation.getId(), invitedText, user);
        auditService.log(user.userId(), user.role(), "CANDIDATE_INVITE", "CANDIDATE", candidateId,
                Map.of("jobId", jobId, "conversationId", conversation.getId()));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("conversationId", conversation.getId());
        result.put("messageId", sent.get("id"));
        result.put("jobId", jobId);
        result.put("jobTitle", job.getTitle());
        result.put("alreadyInvited", false);
        return result;
    }

    // 方法说明：inviteBatch：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> inviteBatch(AuthUser user, List<Long> candidateIds, Long jobId, String message) {
        requireRecruiter(user);
        if (candidateIds == null || candidateIds.isEmpty()) {
            throw BizException.badRequest("请选择要邀请的候选人");
        }
        List<Long> ids = candidateIds.stream().filter(Objects::nonNull).distinct().limit(51).toList();
        if (ids.size() > 50) {
            throw BizException.badRequest("单次最多邀请 50 位候选人");
        }
        int success = 0;
        List<Map<String, Object>> failed = new ArrayList<>();
        for (Long candidateId : ids) {
            try {
                invite(user, candidateId, jobId, message);
                success++;
            } catch (Exception e) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("candidateId", candidateId);
                item.put("message", e.getMessage());
                failed.add(item);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("successCount", success);
        result.put("failedCount", failed.size());
        result.put("failed", failed);
        return result;
    }

    private void requireRecruiter(AuthUser user) {
        if (user == null || !"RECRUITER".equals(user.role()) || user.companyId() == null) {
            throw BizException.forbidden("仅招聘者可搜索候选人");
        }
    }

    private Map<String, Object> toView(Map<String, Object> row, boolean detail) {
        Map<String, Object> view = new LinkedHashMap<>(row);
        String visibility = view.get("resumeVisibility") == null ? "" : String.valueOf(view.get("resumeVisibility"));
        boolean anonymous = "ANONYMOUS".equals(visibility);
        Object skills = view.get("skills");
        view.put("skills", parseSkills(skills));
        Object markTags = view.remove("markTags");
        Object markNote = view.remove("markNote");
        Object favorited = view.remove("favorited");
        Object resumeRaw = view.remove("resumeJson");
        view.put("tags", parseSkills(markTags));
        view.put("note", markNote);
        view.put("favorited", boolValue(favorited));
        if (detail && resumeRaw != null) {
            view.put("resume", parseResumeDocument(resumeRaw));
        }
        view.remove("userId");
        if (anonymous) {
            view.put("realName", maskName(view.get("realName")));
            view.put("currentCompany", null);
            view.put("anonymous", true);
            if (detail) {
                view.remove("resumeText");
                view.remove("resume");
            }
        } else {
            view.put("anonymous", false);
        }
        if (!detail) {
            view.remove("resumeText");
            view.remove("resume");
        }
        return view;
    }

    private Map<String, Object> parseResumeDocument(Object value) {
        if (value == null) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(String.valueOf(value), new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }

    private List<String> parseSkills(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        try {
            return objectMapper.readValue(String.valueOf(value), new TypeReference<>() {
            });
        } catch (Exception e) {
            return List.of(String.valueOf(value));
        }
    }

    private boolean boolValue(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof Number n) {
            return n.intValue() != 0;
        }
        return value != null && ("true".equalsIgnoreCase(String.valueOf(value)) || "1".equals(String.valueOf(value)));
    }

    private String maskName(Object name) {
        if (name == null) {
            return "匿名候选人";
        }
        String text = String.valueOf(name).trim();
        if (text.isEmpty()) {
            return "匿名候选人";
        }
        return text.substring(0, 1) + "**";
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() ? null : text;
    }

    private record MatchContext(Job job, Company company) {
    }
}
