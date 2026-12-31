/*
 * 文件说明：匹配回归测试：覆盖岗位相关性、测试/算法负例、城市/学历上限和活跃度降权。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.domain.CandidatePreference;
import com.recruit.domain.CandidateProfile;
import com.recruit.domain.Company;
import com.recruit.domain.Job;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobMatchingServiceTest {

    private final JobMatchingService service = new JobMatchingService(null, new ObjectMapper(), null);

    @Test
    void goJobDoesNotAcceptJavaCandidateSharingGenericSkills() {
        Job job = job("Go开发工程师", "Go开发", "杭州", "本科", "[\"Go\",\"gin\",\"MySQL\",\"Redis\",\"微服务\"]");
        CandidateProfile profile = profile("Java开发", "Java全栈", "本科", "[\"Java\",\"Spring Boot\",\"MySQL\",\"Redis\",\"微服务\"]");
        CandidatePreference preference = preference("[\"Go开发\"]", "[\"杭州\"]");

        assertFalse(service.hasCoreRelevance(job, profile, preference));
    }

    @Test
    void goJobAcceptsCandidateWithGoEvidence() {
        Job job = job("Go开发工程师", "Go开发", "杭州", "本科", "[\"Go\",\"gin\",\"MySQL\",\"Redis\",\"微服务\"]");
        CandidateProfile profile = profile("Go开发", "Go开发", "本科", "[\"Go\",\"gin\",\"MySQL\"]");

        assertTrue(service.hasCoreRelevance(job, profile, preference("[\"Go开发\"]", "[\"杭州\"]")));
    }

    @Test
    void candidateWithOnlyGoIntentionButNoEvidenceIsNotRelevant() {
        Job job = job("Go开发工程师", "Go开发", "杭州", "本科", "[\"Go\",\"gin\"]");
        CandidateProfile profile = profile("财务", "Go开发", "本科", "[\"财务核算\",\"税务申报\"]");

        assertFalse(service.hasCoreRelevance(job, profile, preference("[\"Go开发\"]", "[\"杭州\"]")));
    }

    @Test
    void javaJobRejectsCandidateWithoutJavaDirection() {
        Job job = job("Java开发工程师", "Java开发", "北京", "本科", "[\"Java\",\"Spring Boot\",\"MySQL\"]");
        CandidateProfile profile = profile("Go开发", "Go开发", "本科", "[\"Go\",\"gin\",\"MySQL\"]");

        assertFalse(service.hasCoreRelevance(job, profile, preference("[\"Java开发\"]", "[\"北京\"]")));
    }

    @Test
    void javaJobAcceptsJavaCandidate() {
        Job job = job("Java开发工程师", "Java开发", "北京", "本科", "[\"Java\",\"Spring Boot\",\"MySQL\"]");
        CandidateProfile profile = profile("Java开发", "Java全栈", "本科", "[\"Java\",\"Spring Boot\",\"MySQL\"]");

        assertTrue(service.hasCoreRelevance(job, profile, preference("[\"Java开发\"]", "[\"北京\"]")));
    }

    @Test
    void testJobDoesNotAcceptUxCandidateWithUsabilityTestingSkill() {
        Job job = job("高级测试工程师", "测试", "北京", "本科", "[\"功能测试\",\"接口测试\",\"自动化测试\"]");
        CandidateProfile profile = profile("UX设计", "测试工程师", "本科", "[\"UX设计\",\"用户研究\",\"可用性测试\"]");

        assertFalse(service.hasCoreRelevance(job, profile, preference("[\"测试工程师\"]", "[\"北京\"]")));
    }

    @Test
    void testJobDoesNotAcceptSecurityCandidateWithPenetrationTestingSkill() {
        Job job = job("高级测试工程师", "测试", "北京", "本科", "[\"功能测试\",\"接口测试\",\"自动化测试\"]");
        CandidateProfile profile = profile("网络安全", "测试工程师", "本科", "[\"网络安全\",\"渗透测试\",\"安全审计\"]");

        assertFalse(service.hasCoreRelevance(job, profile, preference("[\"测试工程师\"]", "[\"北京\"]")));
    }

    @Test
    void testJobAcceptsTestEngineer() {
        Job job = job("高级测试工程师", "测试", "北京", "本科", "[\"功能测试\",\"接口测试\",\"自动化测试\"]");
        CandidateProfile profile = profile("测试工程师", "测试工程师", "本科", "[\"功能测试\",\"接口测试\",\"自动化测试\"]");

        assertTrue(service.hasCoreRelevance(job, profile, preference("[\"测试工程师\"]", "[\"北京\"]")));
    }

    @Test
    void algorithmJobDoesNotAcceptCppCandidateWithGenericAlgorithmKeyword() {
        Job job = job("高级算法工程师", "算法", "北京", "硕士", "[\"机器学习\",\"深度学习\",\"Python\"]");
        CandidateProfile profile = profile("C++开发", "算法工程师", "本科", "[\"C++\",\"STL\",\"数据结构\",\"算法\"]");

        assertFalse(service.hasCoreRelevance(job, profile, preference("[\"算法工程师\"]", "[\"北京\"]")));
    }

    @Test
    void algorithmJobAcceptsAlgorithmEngineer() {
        Job job = job("高级算法工程师", "算法", "北京", "硕士", "[\"机器学习\",\"深度学习\",\"Python\"]");
        CandidateProfile profile = profile("算法工程师", "算法工程师", "硕士", "[\"机器学习\",\"深度学习\",\"Python\",\"推荐系统\"]");

        assertTrue(service.hasCoreRelevance(job, profile, preference("[\"算法工程师\"]", "[\"北京\"]")));
    }

    @Test
    void cityMismatchCapsTalentPoolRuleScoreAt50() {
        Job job = job("Go开发工程师", "Go开发", "上海", "本科", "[\"Go\",\"gin\"]");
        CandidateProfile profile = profile("Go开发", "Go开发", "本科", "[\"Go\",\"gin\"]");
        CandidatePreference preference = preference("[\"Go开发\"]", "[\"北京\"]");

        Map<String, Object> match = service.ruleMatchForJob(job, new Company(), profile, preference);

        assertTrue(((Number) match.get("score")).intValue() <= 50);
        assertTrue(String.valueOf(match.get("reasons")).contains("城市与期望不一致"));
    }

    @Test
    void educationBelowRequirementCapsTalentPoolRuleScoreAt75() {
        Job job = job("Go开发工程师", "Go开发", "北京", "硕士", "[\"Go\",\"gin\"]");
        CandidateProfile profile = profile("Go开发", "Go开发", "本科", "[\"Go\",\"gin\"]");
        CandidatePreference preference = preference("[\"Go开发\"]", "[\"北京\"]");

        Map<String, Object> match = service.ruleMatchForJob(job, new Company(), profile, preference);

        assertTrue(((Number) match.get("score")).intValue() <= 75);
        assertTrue(String.valueOf(match.get("reasons")).contains("学历低于岗位要求"));
    }

    @Test
    void inactiveJobIsDownrankedAndOlderThan30IsHidden() {
        CandidateProfile profile = profile("Go开发", "Go开发", "本科", "[\"Go\",\"gin\"]");
        CandidatePreference preference = preference("[\"Go开发\"]", "[\"北京\"]");

        Job recent = job("Go开发工程师", "Go开发", "北京", "本科", "[\"Go\",\"gin\"]");
        recent.setLastEffectiveActionAt(LocalDateTime.now());
        Job fourDays = job("Go开发工程师", "Go开发", "北京", "本科", "[\"Go\",\"gin\"]");
        fourDays.setLastEffectiveActionAt(LocalDateTime.now().minusDays(4));
        Job hidden = job("Go开发工程师", "Go开发", "北京", "本科", "[\"Go\",\"gin\"]");
        hidden.setLastEffectiveActionAt(LocalDateTime.now().minusDays(31));

        int recentScore = ((Number) service.ruleMatchForJob(recent, new Company(), profile, preference)
                .get("score")).intValue();
        Map<String, Object> downranked = service.ruleMatchForJob(fourDays, new Company(), profile, preference);
        Map<String, Object> hiddenMatch = service.ruleMatchForJob(hidden, new Company(), profile, preference);

        assertTrue(recentScore > ((Number) downranked.get("score")).intValue());
        assertTrue(String.valueOf(downranked.get("reasons")).contains("招聘者 4 天未处理"));
        assertTrue(((Number) hiddenMatch.get("score")).intValue() == 0);
    }

    private Job job(String title, String position, String city, String education, String skills) {
        Job job = new Job();
        job.setTitle(title);
        job.setPositionName(position);
        job.setCity(city);
        job.setEducation(education);
        job.setSkills(skills);
        job.setSalaryMin(20000);
        job.setSalaryMax(30000);
        job.setEmploymentType("DIRECT");
        job.setWorkMode("ONSITE");
        job.setActivityLevel("ACTIVE");
        job.setLastEffectiveActionAt(LocalDateTime.now());
        job.setPublishedAt(LocalDateTime.now());
        job.setExperienceMin(1);
        job.setExperienceMax(5);
        job.setCompanyId(1L);
        return job;
    }

    private CandidateProfile profile(String currentTitle, String jobIntent, String education, String skills) {
        CandidateProfile profile = new CandidateProfile();
        profile.setId(1L);
        profile.setCurrentTitle(currentTitle);
        profile.setJobIntent(jobIntent);
        profile.setEducation(education);
        profile.setWorkYears(new BigDecimal("3"));
        profile.setSkills(skills);
        return profile;
    }

    private CandidatePreference preference(String expectedTitles, String cities) {
        CandidatePreference preference = new CandidatePreference();
        preference.setExpectedTitles(expectedTitles);
        preference.setCities(cities);
        preference.setSalaryMin(20000);
        preference.setSalaryMax(30000);
        preference.setWorkModes("[\"ONSITE\"]");
        preference.setAcceptOutsourcing(true);
        preference.setAcceptDispatch(true);
        preference.setAcceptHeadhunter(true);
        return preference;
    }
}
