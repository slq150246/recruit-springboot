/*
 * 文件说明：启动数据迁移：补列、标准岗位迁移、城市/学历归一化、简历学历修正、旧数据修复以及启动时搜索索引重建。
 * 主要公开能力：run。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.util.LocationNormalizer;
import com.recruit.util.PositionCatalog;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Component
public class DictionaryMigrationService implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;
    private final SearchIndexService searchIndexService;
    private final ObjectMapper objectMapper;

    public DictionaryMigrationService(JdbcTemplate jdbcTemplate, SearchIndexService searchIndexService,
                                      ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.searchIndexService = searchIndexService;
        this.objectMapper = objectMapper;
    }

    // 方法说明：run：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Override
    public void run(ApplicationArguments args) {
        try {
            addColumnIfMissing("job_report", "second_reviewer_id", "BIGINT UNSIGNED DEFAULT NULL");
            addColumnIfMissing("job_report", "second_reviewed_at", "DATETIME(3) DEFAULT NULL");
            addColumnIfMissing("job_report", "second_review_note", "TEXT");
            addColumnIfMissing("job_report", "pending_violation_type", "VARCHAR(32) DEFAULT NULL");
            addColumnIfMissing("user_account", "auditor_permissions", "VARCHAR(255) DEFAULT NULL");
            addColumnIfMissing("company", "industries", "VARCHAR(512) DEFAULT NULL");
            addColumnIfMissing("company", "archived_at", "DATETIME(3) DEFAULT NULL");
            addColumnIfMissing("job", "position_name", "VARCHAR(100) NOT NULL DEFAULT ''");
            int archivedCompanies = jdbcTemplate.update("UPDATE company c SET archived_at = NOW(3) "
                    + "WHERE c.archived_at IS NULL AND NOT EXISTS ("
                    + "SELECT 1 FROM recruiter_profile r WHERE r.company_id = c.id AND r.status = 'ACTIVE')");
            if (archivedCompanies > 0) {
                log.info("Archived {} companies without active members", archivedCompanies);
            }
            int jobsChanged = migrateJobPositions();
            int profilesChanged = migrateCandidateProfiles();
            int locationsChanged = migrateCandidateLocations();
            int resumeDegreesChanged = migrateResumeDegrees();
            int preferencesChanged = migrateCandidatePreferences();
            if (jobsChanged + profilesChanged + locationsChanged + resumeDegreesChanged + preferencesChanged > 0) {
                log.info("Data migration updated {} jobs, {} profiles, {} locations, {} resume documents and {} preferences",
                        jobsChanged, profilesChanged, locationsChanged, resumeDegreesChanged, preferencesChanged);
            }
            // Repair the search index from MySQL on every startup. This keeps job search
            // correct even if Kafka/outbox delivery was briefly unavailable.
            searchIndexService.reindexAll();
        } catch (Exception e) {
            log.warn("Dictionary migration skipped: {}", e.getMessage());
        }
    }

    private int migrateJobPositions() {
        int changed = 0;
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id, title, position_name FROM job WHERE position_name IS NULL OR position_name = ''")) {
            Object id = row.get("id");
            String position = PositionCatalog.standard(String.valueOf(row.get("position_name")));
            if (position == null) {
                position = PositionCatalog.standardOrOther(String.valueOf(row.get("title")));
            }
            if (!Objects.equals(position, row.get("position_name"))) {
                jdbcTemplate.update("UPDATE job SET position_name = ? WHERE id = ?", position, id);
                changed++;
            }
        }
        return changed;
    }

    private int migrateCandidateProfiles() {
        int changed = 0;
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id, current_title, job_intent FROM candidate_profile")) {
            String currentTitle = mapPosition(row.get("current_title"));
            String jobIntent = mapPosition(row.get("job_intent"));
            if (!Objects.equals(currentTitle, row.get("current_title"))
                    || !Objects.equals(jobIntent, row.get("job_intent"))) {
                jdbcTemplate.update("UPDATE candidate_profile SET current_title = ?, job_intent = ? WHERE id = ?",
                        currentTitle, jobIntent, row.get("id"));
                changed++;
            }
        }
        return changed;
    }

    private int migrateCandidateLocations() {
        int changed = 0;
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id, current_city, education FROM candidate_profile")) {
            Object rawCity = row.get("current_city");
            Object rawEducation = row.get("education");
            String city = LocationNormalizer.normalizeCity(rawCity == null ? null : String.valueOf(rawCity));
            String education = LocationNormalizer.normalizeEducation(rawEducation == null ? null : String.valueOf(rawEducation));
            if (!Objects.equals(city, rawCity) || !Objects.equals(education, rawEducation)) {
                jdbcTemplate.update("UPDATE candidate_profile SET current_city = ?, education = ? WHERE id = ?",
                        city, education, row.get("id"));
                changed++;
            }
        }
        return changed;
    }

    private int migrateResumeDegrees() {
        int changed = 0;
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id, structured_json FROM candidate_resume_version WHERE structured_json IS NOT NULL")) {
            Object raw = row.get("structured_json");
            String normalized = normalizeResumeDocumentJson(raw == null ? null : String.valueOf(raw));
            if (normalized != null && !normalized.equals(String.valueOf(raw))) {
                jdbcTemplate.update("UPDATE candidate_resume_version SET structured_json = ? WHERE id = ?",
                        normalized, row.get("id"));
                changed++;
            }
        }
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id, resume_json FROM candidate_profile WHERE resume_json IS NOT NULL")) {
            Object raw = row.get("resume_json");
            String normalized = normalizeResumeDocumentJson(raw == null ? null : String.valueOf(raw));
            if (normalized != null && !normalized.equals(String.valueOf(raw))) {
                jdbcTemplate.update("UPDATE candidate_profile SET resume_json = ? WHERE id = ?",
                        normalized, row.get("id"));
                changed++;
            }
        }
        return changed;
    }

    private String normalizeResumeDocumentJson(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            Map<String, Object> document = objectMapper.readValue(raw, new TypeReference<>() {
            });
            Object educationValue = document.get("education");
            if (!(educationValue instanceof List<?> education)) {
                return null;
            }
            boolean changed = false;
            for (Object item : education) {
                if (!(item instanceof Map<?, ?> rawItem)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> entry = (Map<String, Object>) rawItem;
                Object degreeValue = entry.get("degree");
                if (degreeValue == null) {
                    continue;
                }
                String degree = LocationNormalizer.normalizeResumeDegree(String.valueOf(degreeValue));
                if (!Objects.equals(degree, degreeValue)) {
                    if (degree == null) {
                        entry.remove("degree");
                    } else {
                        entry.put("degree", degree);
                    }
                    changed = true;
                }
            }
            return changed ? objectMapper.writeValueAsString(document) : null;
        } catch (Exception e) {
            return null;
        }
    }

    private int migrateCandidatePreferences() {
        int changed = 0;
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id, expected_titles FROM candidate_preference WHERE expected_titles IS NOT NULL")) {
            Object raw = row.get("expected_titles");
            try {
                List<String> values = objectMapper.readValue(String.valueOf(raw), new TypeReference<>() {
                });
                LinkedHashSet<String> mapped = new LinkedHashSet<>();
                for (String value : values) {
                    String position = mapPosition(value);
                    if (position != null) {
                        mapped.add(position);
                    }
                    if (mapped.size() >= 3) {
                        break;
                    }
                }
                List<String> mappedList = new ArrayList<>(mapped);
                if (values.equals(mappedList)) {
                    continue;
                }
                String json = objectMapper.writeValueAsString(mappedList);
                jdbcTemplate.update("UPDATE candidate_preference SET expected_titles = ? WHERE id = ?",
                        json, row.get("id"));
                changed++;
            } catch (Exception e) {
                log.warn("Position preference migration skipped for id {}: {}", row.get("id"), e.getMessage());
            }
        }
        return changed;
    }

    private String mapPosition(Object value) {
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        return PositionCatalog.standardOrOther(String.valueOf(value));
    }

    private void addColumnIfMissing(String table, String column, String definition) {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS " +
                            "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?",
                    Integer.class, table, column);
            if (count == null || count == 0) {
                jdbcTemplate.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            }
        } catch (Exception e) {
            log.warn("Schema migration skipped for {}.{}: {}", table, column, e.getMessage());
        }
    }
}
