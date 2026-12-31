/*
 * 文件说明：Elasticsearch 索引服务：建索引/映射、岗位文档写入/删除、关键词/过滤/分页查询；MySQL 兜底由搜索服务处理。
 * 主要公开能力：init、ensureIndex、indexJob、deleteJob、search、reindexAll。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.domain.Company;
import com.recruit.domain.Job;
import com.recruit.dto.SearchQuery;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.JobMapper;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
public class SearchIndexService {

    private final RestClient esRestClient;
    private final ObjectMapper objectMapper;
    private final JobMapper jobMapper;
    private final CompanyMapper companyMapper;
    private final String index;

    public SearchIndexService(@Qualifier("esRestClient") RestClient esRestClient,
                              ObjectMapper objectMapper,
                              JobMapper jobMapper,
                              CompanyMapper companyMapper,
                              @Value("${app.es.index:recruit_jobs}") String index) {
        this.esRestClient = esRestClient;
        this.objectMapper = objectMapper;
        this.jobMapper = jobMapper;
        this.companyMapper = companyMapper;
        this.index = index;
    }

    // 方法说明：init：更新、同步或初始化对应数据；保持已有业务约束。
    @PostConstruct
    public void init() {
        try {
            ensureIndex();
        } catch (Exception e) {
            log.warn("Elasticsearch index initialisation failed, search will fall back to MySQL: {}", e.getMessage());
        }
    }

    // 方法说明：ensureIndex：更新、同步或初始化对应数据；保持已有业务约束。
    public void ensureIndex() {
        try {
            esRestClient.get().uri("/" + index).retrieve().toBodilessEntity();
            ensureIndustryMapping();
            ensureDedupeMapping();
            ensurePositionMapping();
            return;
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() != 404) {
                throw e;
            }
        }
        Map<String, Object> body = indexDefinition();
        esRestClient.put().uri("/" + index)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
        log.info("Created Elasticsearch index {}", index);
    }

    private void ensureIndustryMapping() {
        try {
            esRestClient.put().uri("/" + index + "/_mapping")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("properties", Map.of("industry", Map.of("type", "keyword"))))
                    .retrieve().toBodilessEntity();
        } catch (Exception e) {
            log.debug("Elasticsearch industry mapping already present or update skipped: {}", e.getMessage());
        }
    }

    private void ensureDedupeMapping() {
        try {
            esRestClient.put().uri("/" + index + "/_mapping")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("properties", Map.of("dedupeKey", Map.of("type", "keyword"))))
                    .retrieve().toBodilessEntity();
        } catch (Exception e) {
            log.debug("Elasticsearch dedupe mapping already present or update skipped: {}", e.getMessage());
        }
    }

    private void ensurePositionMapping() {
        try {
            esRestClient.put().uri("/" + index + "/_mapping")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("properties", Map.of("positionName", Map.of("type", "keyword"))))
                    .retrieve().toBodilessEntity();
        } catch (Exception e) {
            log.debug("Elasticsearch position mapping already present or update skipped: {}", e.getMessage());
        }
    }

    // 方法说明：indexJob：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void indexJob(Long jobId) {
        Job job = jobMapper.findJobById(jobId);
        if (job == null) {
            deleteJob(jobId);
            return;
        }
        Company company = companyMapper.findCompanyById(job.getCompanyId());
        Map<String, Object> document = toDocument(job, company);
        esRestClient.put().uri("/" + index + "/_doc/" + jobId + "?refresh=wait_for")
                .contentType(MediaType.APPLICATION_JSON)
                .body(document)
                .retrieve()
                .toBodilessEntity();
    }

    // 方法说明：删除岗位：校验投递关系，清理关联数据与搜索索引。
    public void deleteJob(Long jobId) {
        try {
            esRestClient.delete().uri("/" + index + "/_doc/" + jobId + "?refresh=wait_for")
                    .retrieve().toBodilessEntity();
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() != 404) {
                throw e;
            }
        }
    }

    // 方法说明：搜索入口：按当前查询条件召回、过滤、排序并返回分页结果。
    public EsSearchResult search(SearchQuery query) {
        Map<String, Object> body = buildSearchBody(query);
        String raw = esRestClient.post().uri("/" + index + "/_search")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
        try {
            JsonNode root = objectMapper.readTree(raw == null ? "{}" : raw);
            JsonNode uniqueJobs = root.path("aggregations").path("uniqueJobs").path("value");
            long total = uniqueJobs.isMissingNode()
                    ? root.path("hits").path("total").path("value").asLong(0)
                    : uniqueJobs.asLong(0);
            List<Long> ids = new ArrayList<>();
            for (JsonNode hit : root.path("hits").path("hits")) {
                List<String> parts = new ArrayList<>();
                hit.path("_id").asText("");
                String id = hit.path("_id").asText("");
                if (!id.isBlank()) {
                    ids.add(Long.parseLong(id));
                }
            }
            return new EsSearchResult(ids, total);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse Elasticsearch response", e);
        }
    }

    // 方法说明：reindexAll：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void reindexAll() {
        ensureIndex();
        List<Job> jobs = jobMapper.listPublishedJobs();
        for (Job job : jobs) {
            try {
                Company company = companyMapper.findCompanyById(job.getCompanyId());
                Map<String, Object> document = toDocument(job, company);
                esRestClient.put().uri("/" + index + "/_doc/" + job.getId() + "?refresh=false")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(document)
                        .retrieve()
                        .toBodilessEntity();
            } catch (Exception e) {
                log.warn("Reindex job {} failed: {}", job.getId(), e.getMessage());
            }
        }
        try {
            deleteStaleDocuments(jobs.stream().map(Job::getId).toList());
        } catch (Exception e) {
            log.warn("Deleting stale ES job documents failed: {}", e.getMessage());
        }
        try {
            esRestClient.post().uri("/" + index + "/_refresh").retrieve().toBodilessEntity();
        } catch (Exception e) {
            log.warn("ES refresh failed: {}", e.getMessage());
        }
    }

    private void deleteStaleDocuments(List<Long> currentIds) {
        Map<String, Object> query;
        if (currentIds == null || currentIds.isEmpty()) {
            query = Map.of("match_all", Map.of());
        } else {
            query = Map.of("bool", Map.of(
                    "must_not", List.of(Map.of("terms", Map.of("jobId", currentIds)))
            ));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("query", query);
        esRestClient.post().uri("/" + index + "/_delete_by_query?refresh=true&conflicts=proceed")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    private Map<String, Object> buildSearchBody(SearchQuery q) {
        List<Map<String, Object>> filters = new ArrayList<>();
        List<Map<String, Object>> must = new ArrayList<>();
        List<Map<String, Object>> mustNot = new ArrayList<>();

        filters.add(Map.of("term", Map.of("lifecycleStatus", "PUBLISHED")));
        filters.add(Map.of("term", Map.of("moderationStatus", "NORMAL")));
        if (!q.isIncludeDormant()) {
            filters.add(Map.of("terms", Map.of("activityLevel", List.of("ACTIVE", "LOW"))));
            long activeSince = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000;
            filters.add(Map.of("range", Map.of("lastEffectiveActionAt", Map.of("gte", activeSince))));
        }
        if (q.isOnlyDirect()) {
            filters.add(Map.of("term", Map.of("employmentType", "DIRECT")));
        } else if (q.getEmploymentTypes() != null && !q.getEmploymentTypes().isEmpty()) {
            filters.add(Map.of("terms", Map.of("employmentType", q.getEmploymentTypes())));
        }
        if (q.getExcludedEmploymentTypes() != null && !q.getExcludedEmploymentTypes().isEmpty()) {
            mustNot.add(Map.of("terms", Map.of("employmentType", q.getExcludedEmploymentTypes())));
        }
        if (q.getCities() != null && !q.getCities().isEmpty()) {
            filters.add(Map.of("terms", Map.of("city", q.getCities())));
        }
        if (q.getIndustries() != null && !q.getIndustries().isEmpty()) {
            filters.add(Map.of("terms", Map.of("industry", q.getIndustries())));
        }
        if (q.getSalaryMin() != null) {
            filters.add(Map.of("range", Map.of("salaryMax", Map.of("gte", q.getSalaryMin()))));
        }
        if (q.getSalaryMax() != null) {
            filters.add(Map.of("range", Map.of("salaryMin", Map.of("lte", q.getSalaryMax()))));
        }
        if (q.getWorkModes() != null && !q.getWorkModes().isEmpty()) {
            filters.add(Map.of("terms", Map.of("workMode", q.getWorkModes())));
        }
        if (q.getCompanyTypes() != null && !q.getCompanyTypes().isEmpty()) {
            filters.add(Map.of("terms", Map.of("companyType", q.getCompanyTypes())));
        }
        if (q.isOnlyVerified()) {
            filters.add(Map.of("term", Map.of("companyVerified", true)));
        }
        if (q.getExcludeCompanyIds() != null && !q.getExcludeCompanyIds().isEmpty()) {
            mustNot.add(Map.of("terms", Map.of("companyId", q.getExcludeCompanyIds())));
        }
        if (q.getExcludeJobIds() != null && !q.getExcludeJobIds().isEmpty()) {
            mustNot.add(Map.of("terms", Map.of("jobId", q.getExcludeJobIds())));
        }
        if (q.isActive7d()) {
            long from = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000;
            filters.add(Map.of("range", Map.of("lastEffectiveActionAt", Map.of("gte", from))));
        }
        if (q.getKeyword() != null && !q.getKeyword().isBlank()) {
            must.add(Map.of("multi_match", Map.of(
                    "query", q.getKeyword().trim(),
                    "fields", List.of("title^2", "searchText", "companyName"),
                    "operator", "or")));
        }
        if (q.getTitles() != null && !q.getTitles().isEmpty()) {
            filters.add(Map.of("terms", Map.of("positionName", q.getTitles())));
        }

        Map<String, Object> bool = new LinkedHashMap<>();
        bool.put("filter", filters);
        if (!must.isEmpty()) {
            bool.put("must", must);
        }
        if (!mustNot.isEmpty()) {
            bool.put("must_not", mustNot);
        }
        if ("recommended".equalsIgnoreCase(q.getSort())
                && ((q.getBoostSkills() != null && !q.getBoostSkills().isEmpty())
                || (q.getBoostTitles() != null && !q.getBoostTitles().isEmpty()))) {
            List<Map<String, Object>> should = new ArrayList<>();
            if (q.getBoostSkills() != null && !q.getBoostSkills().isEmpty()) {
                should.add(Map.of("terms", Map.of("skills", q.getBoostSkills(), "boost", 4.0)));
            }
            if (q.getBoostTitles() != null && !q.getBoostTitles().isEmpty()) {
                should.add(Map.of("multi_match", Map.of(
                        "query", String.join(" ", q.getBoostTitles()),
                        "fields", List.of("title^3", "searchText"),
                        "operator", "or",
                        "boost", 2.0)));
            }
            bool.put("should", should);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("query", Map.of("bool", bool));
        int page = Math.max(q.getPage(), 1);
        int size = Math.min(Math.max(q.getSize(), 1), 50);
        body.put("from", (page - 1) * size);
        body.put("size", size);
        body.put("track_total_hits", true);
        List<Map<String, Object>> sort = new ArrayList<>();
        boolean keywordSearch = (q.getKeyword() != null && !q.getKeyword().isBlank())
                || (q.getTitles() != null && !q.getTitles().isEmpty());
        if (keywordSearch || "recommended".equalsIgnoreCase(q.getSort())) {
            sort.add(Map.of("_score", Map.of("order", "desc")));
        }
        sort.add(Map.of("companyVerified", Map.of("order", "desc", "missing", "_last")));
        sort.add(Map.of("lastEffectiveActionAt", Map.of("order", "desc", "missing", "_last")));
        body.put("sort", sort);
        body.put("collapse", Map.of("field", "dedupeKey"));
        // Use an exact distinct count here. The cardinality aggregation is
        // approximate and can report 10001 for 10000 unique jobs, which breaks
        // the total/pagination contract.
        Map<String, Object> exactDistinct = new LinkedHashMap<>();
        exactDistinct.put("init_script", "state.keys = new HashMap();");
        exactDistinct.put("map_script", "state.keys.put(doc['dedupeKey'].value, 1);");
        exactDistinct.put("combine_script", "return state.keys;");
        exactDistinct.put("reduce_script", "Map all = new HashMap(); for (s in states) { all.putAll(s); } return all.size();");
        body.put("aggs", Map.of("uniqueJobs", Map.of("scripted_metric", exactDistinct)));
        return body;
    }

    private Map<String, Object> indexDefinition() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("jobId", Map.of("type", "long"));
        properties.put("companyId", Map.of("type", "long"));
        properties.put("dedupeKey", Map.of("type", "keyword"));
        properties.put("title", Map.of(
                "type", "text",
                "analyzer", "cjk",
                "fields", Map.of("keyword", Map.of("type", "keyword", "ignore_above", 256))));
        properties.put("positionName", Map.of("type", "keyword"));
        properties.put("searchText", Map.of("type", "text", "analyzer", "cjk"));
        properties.put("companyName", Map.of(
                "type", "text",
                "analyzer", "cjk",
                "fields", Map.of("keyword", Map.of("type", "keyword", "ignore_above", 256))));
        properties.put("companyType", Map.of("type", "keyword"));
        properties.put("companyVerified", Map.of("type", "boolean"));
        properties.put("skills", Map.of("type", "keyword"));
        properties.put("city", Map.of("type", "keyword"));
        properties.put("industry", Map.of("type", "keyword"));
        properties.put("salaryMin", Map.of("type", "integer"));
        properties.put("salaryMax", Map.of("type", "integer"));
        properties.put("employmentType", Map.of("type", "keyword"));
        properties.put("workMode", Map.of("type", "keyword"));
        properties.put("workSiteType", Map.of("type", "keyword"));
        properties.put("lifecycleStatus", Map.of("type", "keyword"));
        properties.put("moderationStatus", Map.of("type", "keyword"));
        properties.put("activityLevel", Map.of("type", "keyword"));
        properties.put("lastEffectiveActionAt", Map.of("type", "date"));
        properties.put("publishedAt", Map.of("type", "date"));
        properties.put("expiresAt", Map.of("type", "date"));
        properties.put("replyRate30d", Map.of("type", "float"));
        properties.put("applications30d", Map.of("type", "integer"));

        Map<String, Object> mappings = new LinkedHashMap<>();
        mappings.put("properties", properties);
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("number_of_shards", 1);
        settings.put("number_of_replicas", 0);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("settings", settings);
        body.put("mappings", mappings);
        return body;
    }

    private Map<String, Object> toDocument(Job job, Company company) {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("jobId", job.getId());
        doc.put("companyId", job.getCompanyId());
        doc.put("dedupeKey", dedupeKey(job));
        doc.put("title", job.getTitle());
        doc.put("positionName", job.getPositionName());
        doc.put("searchText", joinText(job.getSearchText(), job.getPositionName()));
        doc.put("companyName", company == null ? null : company.getName());
        doc.put("companyType", company == null ? null : company.getCompanyType());
        doc.put("companyVerified", company != null && "VERIFIED".equals(company.getVerifiedStatus()));
        doc.put("skills", parseList(job.getSkills()));
        doc.put("city", job.getCity());
        doc.put("industry", job.getIndustry());
        doc.put("salaryMin", job.getSalaryMin());
        doc.put("salaryMax", job.getSalaryMax());
        doc.put("employmentType", job.getEmploymentType());
        doc.put("workMode", job.getWorkMode());
        doc.put("workSiteType", job.getWorkSiteType());
        doc.put("lifecycleStatus", job.getLifecycleStatus());
        doc.put("moderationStatus", job.getModerationStatus());
        doc.put("activityLevel", job.getActivityLevel());
        doc.put("lastEffectiveActionAt", epoch(job.getLastEffectiveActionAt()));
        doc.put("publishedAt", epoch(job.getPublishedAt()));
        doc.put("expiresAt", epoch(job.getExpiresAt()));
        doc.put("replyRate30d", job.getReplyRate30d());
        doc.put("applications30d", job.getApplications30d());
        return doc;
    }

    private String joinText(String first, String second) {
        return ((first == null ? "" : first) + " " + (second == null ? "" : second)).trim();
    }

    private String dedupeKey(Job job) {
        return normalizeDedupe(job.getTitle()) + "|" + job.getCompanyId() + "|" + normalizeDedupe(job.getCity());
    }

    private String normalizeDedupe(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    }

    private List<String> parseList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, List.class);
        } catch (Exception e) {
            return List.of(json);
        }
    }

    private Long epoch(LocalDateTime time) {
        if (time == null) {
            return null;
        }
        return time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    public record EsSearchResult(List<Long> ids, long total) {
    }
}
