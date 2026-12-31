/*
 * 文件说明：岗位搜索服务：构建查询、ES 检索与 MySQL 兜底、MySQL 卡片回填、规则匹配、推荐排序和活跃岗位过滤。
 * 主要公开能力：search、detail。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.common.BizException;
import com.recruit.common.PageResp;
import com.recruit.domain.CandidatePreference;
import com.recruit.domain.CandidateProfile;
import com.recruit.domain.Company;
import com.recruit.domain.Job;
import com.recruit.domain.JobApplication;
import com.recruit.dto.SearchQuery;
import com.recruit.mapper.ApplicationMapper;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.FeedbackMapper;
import com.recruit.mapper.JobMapper;
import com.recruit.mapper.UserMapper;
import com.recruit.security.AuthUser;
import com.recruit.util.ActivityDecay;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Slf4j
@Service
public class JobSearchService {

    private final SearchIndexService searchIndexService;
    private final JobMapper jobMapper;
    private final UserMapper userMapper;
    private final CompanyMapper companyMapper;
    private final ApplicationMapper applicationMapper;
    private final FeedbackMapper feedbackMapper;
    private final ObjectMapper objectMapper;
    private final JobMatchingService jobMatchingService;
    private final JobAccessService jobAccessService;
    private final CandidateReadinessService candidateReadinessService;

    public JobSearchService(SearchIndexService searchIndexService, JobMapper jobMapper,
                            UserMapper userMapper, CompanyMapper companyMapper,
                            ApplicationMapper applicationMapper, FeedbackMapper feedbackMapper,
                            ObjectMapper objectMapper, JobMatchingService jobMatchingService,
                            JobAccessService jobAccessService, CandidateReadinessService candidateReadinessService) {
        this.searchIndexService = searchIndexService;
        this.jobMapper = jobMapper;
        this.userMapper = userMapper;
        this.companyMapper = companyMapper;
        this.applicationMapper = applicationMapper;
        this.feedbackMapper = feedbackMapper;
        this.objectMapper = objectMapper;
        this.jobMatchingService = jobMatchingService;
        this.jobAccessService = jobAccessService;
        this.candidateReadinessService = candidateReadinessService;
    }

    // 方法说明：搜索入口：按当前查询条件召回、过滤、排序并返回分页结果。
    public PageResp<Map<String, Object>> search(AuthUser current, String keyword, String city,
                                                Integer salaryMin, Integer salaryMax, Boolean onlyDirect,
                                                String employmentTypes, Boolean active7d, String workModes,
                                                String companyTypes, String industries, String titles,
                                                Boolean usePreferences, Boolean relaxPreferences, Boolean onlyVerified,
                                                int page, int size, String sort) {
        SearchQuery q = buildQuery(current, keyword, city, salaryMin, salaryMax, onlyDirect,
                employmentTypes, active7d, workModes, companyTypes, industries, titles, usePreferences,
                relaxPreferences, onlyVerified, page, size, sort);
        CandidateProfile profile = current == null || current.candidateId() == null ? null
                : userMapper.findCandidateByUserId(current.userId());
        CandidatePreference preference = current == null || current.candidateId() == null ? null
                : userMapper.findPreferenceByCandidateId(current.candidateId());
        boolean recommendationReady = profile != null
                && candidateReadinessService.ready(profile, preference);
        boolean recommended = "recommended".equalsIgnoreCase(q.getSort()) && recommendationReady;
        List<Map<String, Object>> cards;
        long total;
        try {
            SearchIndexService.EsSearchResult es = searchIndexService.search(q);
            total = es.total();
            List<Long> ids = es.ids();
            if (ids.isEmpty()) {
                return PageResp.of(List.of(), q.getPage(), q.getSize(), total);
            }
            List<Map<String, Object>> found = jobMapper.listCardsByIds(ids);
            Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
            for (Map<String, Object> card : found) {
                Object id = card.get("jobId");
                if (id instanceof Number n) {
                    byId.put(n.longValue(), card);
                }
            }
            cards = new ArrayList<>();
            for (Long id : ids) {
                Map<String, Object> card = byId.get(id);
                if (card != null) {
                    cards.add(decorateCard(card, q));
                }
            }
        } catch (Exception e) {
            log.warn("Elasticsearch search failed, falling back to MySQL: {}", e.getMessage());
            cards = fallbackSearch(q);
            total = cards.size();
            int from = Math.min((q.getPage() - 1) * q.getSize(), cards.size());
            int to = Math.min(from + q.getSize(), cards.size());
            cards = new ArrayList<>(cards.subList(from, to));
        }
        finalizeCards(cards, recommendationReady ? profile : null, preference, recommended);
        return PageResp.of(cards, q.getPage(), q.getSize(), total);
    }

    private void finalizeCards(List<Map<String, Object>> cards, CandidateProfile profile,
                               CandidatePreference preference, boolean recommended) {
        if (cards == null || cards.isEmpty()) {
            return;
        }
        if (profile != null) {
            jobMatchingService.enrich(cards, profile, preference, recommended);
        }
    }

    // 方法说明：detail：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public Map<String, Object> detail(Long jobId, AuthUser current) {
        Job job = jobMapper.findJobById(jobId);
        if (job == null) {
            throw BizException.notFound("岗位不存在");
        }
        boolean owner = false;
        boolean admin = current != null && "ADMIN".equals(current.role());
        if (current != null && "RECRUITER".equals(current.role()) && Objects.equals(current.companyId(), job.getCompanyId())) {
            owner = jobAccessService.canView(job, companyMapper.findRecruiterByUserId(current.userId()));
        }
        boolean publicVisible = "PUBLISHED".equals(job.getLifecycleStatus())
                && ("NORMAL".equals(job.getModerationStatus()) || "PENDING_REVIEW".equals(job.getModerationStatus()));
        if (!publicVisible && !owner && !admin) {
            throw BizException.notFound("岗位已下架或不可见");
        }
        Company company = companyMapper.findCompanyById(job.getCompanyId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("job", job);
        result.put("company", company);
        result.put("applied", false);
        if (current != null && current.candidateId() != null) {
            JobApplication application = applicationMapper.findByJobAndCandidate(jobId, current.candidateId());
            result.put("applied", application != null && !"WITHDRAWN".equals(application.getStatus()));
            CandidateProfile profile = userMapper.findCandidateByUserId(current.userId());
            CandidatePreference preference = userMapper.findPreferenceByCandidateId(current.candidateId());
            if (profile != null && candidateReadinessService.ready(profile, preference)) {
                result.put("match", jobMatchingService.ruleMatchForJob(job, company, profile, preference));
            }
        }
        if ("DORMANT".equals(job.getActivityLevel())) {
            result.put("warning", "该岗位 30 天无有效操作，请谨慎投递");
        } else if ("EXPIRED".equals(job.getLifecycleStatus()) || "CLOSED".equals(job.getLifecycleStatus())) {
            result.put("warning", "该岗位已关闭或过期");
        } else if (!"NORMAL".equals(job.getModerationStatus())) {
            result.put("warning", "该岗位正在审核中");
        }
        return result;
    }

    private SearchQuery buildQuery(AuthUser current, String keyword, String city, Integer salaryMin,
                                   Integer salaryMax, Boolean onlyDirect, String employmentTypes,
                                   Boolean active7d, String workModes, String companyTypes,
                                   String industries, String titles, Boolean usePreferences,
                                   Boolean relaxPreferences, Boolean onlyVerified,
                                   int page, int size, String sort) {
        SearchQuery q = new SearchQuery();
        q.setPage(Math.max(page, 1));
        q.setSize(Math.min(Math.max(size, 1), 50));
        q.setKeyword(keyword == null ? null : keyword.trim());
        q.setActive7d(Boolean.TRUE.equals(active7d));
        String normalizedSort = sort == null ? "" : sort.trim().toLowerCase();
        if (!"recommended".equals(normalizedSort) && !"latest".equals(normalizedSort)) {
            normalizedSort = "";
        }
        if (normalizedSort.isBlank()) {
            normalizedSort = current != null && current.candidateId() != null ? "recommended" : "latest";
        }
        q.setSort(normalizedSort);
        List<String> cities = splitCsv(city);
        q.setCities(cities);
        q.setSalaryMin(salaryMin);
        q.setSalaryMax(salaryMax);
        q.setEmploymentTypes(splitCsv(employmentTypes));
        q.setWorkModes(splitCsv(workModes));
        q.setCompanyTypes(splitCsv(companyTypes));
        q.setIndustries(splitCsv(industries));
        q.setTitles(splitCsv(titles));
        q.setOnlyVerified(Boolean.TRUE.equals(onlyVerified));

        CandidatePreference pref = null;
        CandidateProfile profile = null;
        if (current != null && current.candidateId() != null) {
            pref = userMapper.findPreferenceByCandidateId(current.candidateId());
            profile = userMapper.findCandidateByUserId(current.userId());
        }
        boolean profileReady = profile != null && candidateReadinessService.ready(profile, pref);
        if (!profileReady && "recommended".equalsIgnoreCase(q.getSort())) {
            q.setSort("latest");
        }
        if (profileReady && "recommended".equals(q.getSort())) {
            q.setBoostSkills(parseStringList(profile.getSkills()));
            List<String> boostTitles = new ArrayList<>();
            if (profile.getJobIntent() != null && !profile.getJobIntent().isBlank()) {
                boostTitles.add(profile.getJobIntent());
            }
            if (profile.getCurrentTitle() != null && !profile.getCurrentTitle().isBlank()) {
                boostTitles.add(profile.getCurrentTitle());
            }
            if (pref != null) {
                boostTitles.addAll(parseStringList(pref.getExpectedTitles()));
            }
            q.setBoostTitles(boostTitles.stream().distinct().toList());
        }
        boolean relaxed = Boolean.TRUE.equals(relaxPreferences);
        // Preferences are a front-end default, not a hidden server-side filter.
        // Only apply them here when a caller explicitly asks for them, otherwise
        // clearing every search condition must mean "show all jobs".
        boolean applyPreferences = Boolean.TRUE.equals(usePreferences);
        if (applyPreferences && (pref != null || profile != null)) {
            if (q.getCities().isEmpty()) {
                List<String> coreCities = pref == null ? List.of() : parseStringList(pref.getCities());
                if (coreCities.isEmpty() && profile != null && profile.getCurrentCity() != null
                        && !profile.getCurrentCity().isBlank()) {
                    coreCities = List.of(fallbackCity(profile.getCurrentCity()));
                }
                q.setCities(coreCities);
            }
            if (q.getTitles().isEmpty()) {
                List<String> coreTitles = pref == null ? List.of() : parseStringList(pref.getExpectedTitles());
                if (coreTitles.isEmpty() && profile != null && profile.getJobIntent() != null
                        && !profile.getJobIntent().isBlank()) {
                    coreTitles = List.of(profile.getJobIntent());
                }
                q.setTitles(coreTitles);
            }
        }
        if (applyPreferences && pref != null) {
            // Salary and negative preferences are part of the minimum useful intent.
            if (q.getSalaryMin() == null) {
                q.setSalaryMin(pref.getSalaryMin());
            }
            if (q.getSalaryMax() == null) {
                q.setSalaryMax(pref.getSalaryMax());
            }
            if (Boolean.FALSE.equals(pref.getAcceptOutsourcing())) {
                q.getExcludedEmploymentTypes().add("OUTSOURCING");
            }
            if (Boolean.FALSE.equals(pref.getAcceptDispatch())) {
                q.getExcludedEmploymentTypes().add("DISPATCH");
            }
            if (Boolean.FALSE.equals(pref.getAcceptHeadhunter())) {
                q.getExcludedEmploymentTypes().add("HEADHUNTER");
            }
            q.setExcludeCompanyIds(parseLongList(pref.getExcludeCompanyIds()));
            if (onlyDirect == null && Boolean.FALSE.equals(pref.getAcceptOutsourcing())
                    && Boolean.FALSE.equals(pref.getAcceptDispatch())
                    && Boolean.FALSE.equals(pref.getAcceptHeadhunter())) {
                q.setOnlyDirect(true);
            }
        }
        boolean useOptionalPreferences = applyPreferences && pref != null && !relaxed;
        if (useOptionalPreferences) {
            if (q.getIndustries().isEmpty()) {
                q.setIndustries(parseStringList(pref.getExpectedIndustries()));
            }
            if (q.getWorkModes().isEmpty()) {
                q.setWorkModes(parseStringList(pref.getWorkModes()));
            }
        }
        if (Boolean.TRUE.equals(onlyDirect)) {
            q.setOnlyDirect(true);
        }
        if (current != null && current.candidateId() != null) {
            q.setExcludeJobIds(feedbackMapper.listNotInterestedJobIds(current.candidateId()));
        }
        return q;
    }

    private List<Map<String, Object>> fallbackSearch(SearchQuery q) {
        List<Map<String, Object>> all = jobMapper.listAllCards();
        List<Map<String, Object>> filtered = new ArrayList<>();
        for (Map<String, Object> card : all) {
            if (!"PUBLISHED".equals(String.valueOf(card.get("lifecycleStatus")))
                    || !"NORMAL".equals(String.valueOf(card.get("moderationStatus")))) {
                continue;
            }
            if (!q.isIncludeDormant() && "DORMANT".equals(String.valueOf(card.get("activityLevel")))) {
                continue;
            }
            if (!q.isIncludeDormant() && jobHiddenByInactivity(card)) {
                continue;
            }
            String type = String.valueOf(card.get("employmentType"));
            if (q.isOnlyDirect() && !"DIRECT".equals(type)) {
                continue;
            }
            if (!q.getEmploymentTypes().isEmpty() && !q.getEmploymentTypes().contains(type)) {
                continue;
            }
            if (q.getExcludedEmploymentTypes().contains(type)) {
                continue;
            }
            if (!q.getCities().isEmpty() && !q.getCities().contains(String.valueOf(card.get("city")))) {
                continue;
            }
            if (!q.getIndustries().isEmpty()
                    && !q.getIndustries().contains(String.valueOf(card.get("industry")))) {
                continue;
            }
            if (!q.getTitles().isEmpty() && !matchesTitle(card, q.getTitles())) {
                continue;
            }
            if (!q.getWorkModes().isEmpty() && !q.getWorkModes().contains(String.valueOf(card.get("workMode")))) {
                continue;
            }
            if (!q.getCompanyTypes().isEmpty()
                    && !q.getCompanyTypes().contains(String.valueOf(card.get("companyType")))) {
                continue;
            }
            if (q.isOnlyVerified() && !"VERIFIED".equals(String.valueOf(card.get("companyVerified")))) {
                continue;
            }
            Integer salaryMin = asInt(card.get("salaryMin"));
            Integer salaryMax = asInt(card.get("salaryMax"));
            if (q.getSalaryMin() != null && (salaryMax == null || salaryMax < q.getSalaryMin())) {
                continue;
            }
            if (q.getSalaryMax() != null && (salaryMin == null || salaryMin > q.getSalaryMax())) {
                continue;
            }
            Long companyId = asLong(card.get("companyId"));
            if (q.getExcludeCompanyIds().contains(companyId)) {
                continue;
            }
            Long jobId = asLong(card.get("jobId"));
            if (q.getExcludeJobIds().contains(jobId)) {
                continue;
            }
            if (q.getKeyword() != null && !q.getKeyword().isBlank() && !matchesKeyword(card, q.getKeyword())) {
                continue;
            }
            filtered.add(card);
        }
        filtered.sort(Comparator
                .comparingInt((Map<String, Object> c) ->
                        "VERIFIED".equals(String.valueOf(c.get("companyVerified"))) ? 1 : 0).reversed()
                .thenComparing(c -> String.valueOf(c.get("lastEffectiveActionAt")), Comparator.reverseOrder()));
        Set<String> seen = new HashSet<>();
        filtered.removeIf(card -> !seen.add(
                normalizeText(card.get("title")) + "|" + card.get("companyId") + "|" + normalizeText(card.get("city"))));
        for (Map<String, Object> card : filtered) {
            decorateCard(card, q);
        }
        return filtered;
    }

    private boolean matchesTitle(Map<String, Object> card, List<String> titles) {
        Object raw = card.get("positionName");
        String title = normalizeText(raw == null || String.valueOf(raw).isBlank()
                ? card.get("title") : raw);
        if (title.isBlank()) {
            return false;
        }
        for (String expected : titles) {
            String normalized = normalizeText(expected);
            if (!normalized.isBlank() && (title.contains(normalized) || normalized.contains(title))) {
                return true;
            }
        }
        return false;
    }

    private String fallbackCity(String currentCity) {
        String value = currentCity == null ? "" : currentCity.trim();
        int cityEnd = value.indexOf('市');
        if (cityEnd > 0) {
            return value.substring(0, cityEnd);
        }
        return value;
    }

    private boolean jobHiddenByInactivity(Map<String, Object> card) {
        Object lastAction = card.get("lastEffectiveActionAt");
        if (lastAction == null) {
            lastAction = card.get("publishedAt");
        }
        if (lastAction == null) {
            lastAction = card.get("createdAt");
        }
        return ActivityDecay.evaluate(asDateTime(lastAction), LocalDateTime.now()).hidden();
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

    private String normalizeText(Object value) {
        return value == null ? "" : String.valueOf(value).toLowerCase().replaceAll("\\s+", "");
    }

    private boolean matchesKeyword(Map<String, Object> card, String keyword) {
        String haystack = String.valueOf(card.get("title")) + " " + card.get("description") + " "
                + card.get("requirements") + " " + card.get("skills") + " " + card.get("companyName");
        haystack = haystack.toLowerCase();
        for (String token : keyword.toLowerCase().split("\\s+")) {
            if (!token.isBlank() && !haystack.contains(token)) {
                return false;
            }
        }
        return true;
    }

    private Map<String, Object> decorateCard(Map<String, Object> card, SearchQuery q) {
        List<String> reasons = new ArrayList<>();
        String keyword = q.getKeyword() == null ? "" : q.getKeyword().trim().toLowerCase();
        if (!keyword.isBlank() && String.valueOf(card.get("title")).toLowerCase().contains(keyword)) {
            reasons.add("TITLE_MATCH");
        }
        if (!q.getCities().isEmpty() && q.getCities().contains(String.valueOf(card.get("city")))) {
            reasons.add("CITY_MATCH");
        }
        Integer salaryMin = asInt(card.get("salaryMin"));
        Integer salaryMax = asInt(card.get("salaryMax"));
        if (q.getSalaryMin() != null && salaryMax != null && salaryMax >= q.getSalaryMin()) {
            reasons.add("SALARY_OVERLAP");
        }
        if ("DIRECT".equals(String.valueOf(card.get("employmentType")))) {
            reasons.add("DIRECT");
        }
        if ("ACTIVE".equals(String.valueOf(card.get("activityLevel")))) {
            reasons.add("ACTIVE_7D");
        }
        if ("VERIFIED".equals(String.valueOf(card.get("companyVerified")))) {
            reasons.add("VERIFIED_COMPANY");
        }
        if (reasons.isEmpty()) {
            reasons.add("RECOMMENDED");
        }
        card.put("reasonCodes", reasons);
        card.put("reasonText", reasons.stream().map(this::reasonLabel).reduce((a, b) -> a + " · " + b).orElse("推荐"));
        return card;
    }

    private String reasonLabel(String code) {
        return switch (code) {
            case "TITLE_MATCH" -> "关键词匹配";
            case "CITY_MATCH" -> "同城";
            case "SALARY_OVERLAP" -> "薪资区间重叠";
            case "DIRECT" -> "直招";
            case "ACTIVE_7D" -> "近 7 天活跃";
            case "VERIFIED_COMPANY" -> "已认证企业";
            default -> "活跃在招";
        };
    }

    private List<String> splitCsv(String value) {
        List<String> list = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return list;
        }
        for (String part : value.split("[,，]")) {
            if (!part.isBlank()) {
                list.add(part.trim());
            }
        }
        return list;
    }

    private List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private List<Long> parseLongList(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Long>>() {
            });
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private Integer asInt(Object value) {
        if (value instanceof Number n) {
            return n.intValue();
        }
        return value == null ? null : Integer.valueOf(value.toString());
    }

    private Long asLong(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        return value == null ? null : Long.valueOf(value.toString());
    }
}
