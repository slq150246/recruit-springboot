/*
 * 文件说明：启动演示数据初始化：创建基础账号、公司、岗位和样例业务数据。
 * 主要公开能力：run。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.recruit.domain.CandidatePreference;
import com.recruit.domain.CandidateProfile;
import com.recruit.domain.Company;
import com.recruit.domain.Conversation;
import com.recruit.domain.Job;
import com.recruit.domain.JobApplication;
import com.recruit.domain.RecruiterProfile;
import com.recruit.domain.UserAccount;
import com.recruit.mapper.ApplicationMapper;
import com.recruit.mapper.CompanyMapper;
import com.recruit.mapper.JobMapper;
import com.recruit.mapper.UserMapper;
import com.recruit.security.AuthUser;
import com.recruit.util.JobTexts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class DataSeeder implements ApplicationRunner {

    private static final String DEFAULT_PASSWORD = "123456";

    private final UserMapper userMapper;
    private final CompanyMapper companyMapper;
    private final JobMapper jobMapper;
    private final ApplicationMapper applicationMapper;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;
    private final OutboxService outboxService;
    private final ActivityService activityService;
    private final SearchIndexService searchIndexService;
    private final ConversationService conversationService;

    @Value("${app.seed.enabled:true}")
    private boolean enabled;

    public DataSeeder(UserMapper userMapper, CompanyMapper companyMapper, JobMapper jobMapper,
                      ApplicationMapper applicationMapper, PasswordEncoder passwordEncoder,
                      ObjectMapper objectMapper, OutboxService outboxService,
                      ActivityService activityService, SearchIndexService searchIndexService,
                      ConversationService conversationService) {
        this.userMapper = userMapper;
        this.companyMapper = companyMapper;
        this.jobMapper = jobMapper;
        this.applicationMapper = applicationMapper;
        this.passwordEncoder = passwordEncoder;
        this.objectMapper = objectMapper;
        this.outboxService = outboxService;
        this.activityService = activityService;
        this.searchIndexService = searchIndexService;
        this.conversationService = conversationService;
    }

    // 方法说明：run：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        try {
            conversationService.backfillMissing();
            if (userMapper.findUserByPhone("13800000000") != null) {
                return;
            }
            seed();
        } catch (Exception e) {
            log.error("Seed data failed", e);
        }
    }

    private void seed() throws Exception {
        UserAccount admin = createUser("13800000000", "平台管理员", "ADMIN");
        UserAccount candidateUser = createUser("13800000001", "张求职", "CANDIDATE");
        UserAccount recruiterUser1 = createUser("13800000002", "星河招聘", "RECRUITER");
        UserAccount recruiterUser2 = createUser("13800000003", "云帆招聘", "RECRUITER");

        LocalDateTime now = LocalDateTime.now();

        Company xinghe = new Company();
        xinghe.setName("星河科技");
        xinghe.setUnifiedSocialCreditCode("91330100DEMO000001");
        xinghe.setCompanyType("GENERAL");
        xinghe.setIndustry("互联网");
        xinghe.setSize("100-499人");
        xinghe.setCity("杭州");
        xinghe.setAddress("余杭区文一西路");
        xinghe.setDescription("一家专注企业服务的直招科技公司");
        xinghe.setVerifiedStatus("VERIFIED");
        xinghe.setVerifiedAt(now);
        xinghe.setCreatedByUserId(recruiterUser1.getId());
        companyMapper.insertCompany(xinghe);

        Company yunfan = new Company();
        yunfan.setName("云帆人力");
        yunfan.setUnifiedSocialCreditCode("91330100DEMO000002");
        yunfan.setCompanyType("HR_SERVICE");
        yunfan.setIndustry("人力资源服务");
        yunfan.setSize("50-99人");
        yunfan.setCity("杭州");
        yunfan.setAddress("滨江区江南大道");
        yunfan.setDescription("人力外包与驻场服务商");
        yunfan.setVerifiedStatus("VERIFIED");
        yunfan.setVerifiedAt(now);
        yunfan.setCreatedByUserId(recruiterUser2.getId());
        companyMapper.insertCompany(yunfan);

        RecruiterProfile recruiter1 = createRecruiter(recruiterUser1, xinghe, "李招聘", "招聘负责人", now);
        RecruiterProfile recruiter2 = createRecruiter(recruiterUser2, yunfan, "王招聘", "招聘经理", now);

        CandidateProfile candidate = new CandidateProfile();
        candidate.setUserId(candidateUser.getId());
        candidate.setRealName("张求职");
        candidate.setCurrentCity("杭州");
        candidate.setEducation("本科");
        candidate.setMajor("计算机科学与技术");
        candidate.setWorkYears(new java.math.BigDecimal("5.0"));
        candidate.setCurrentTitle("Java 后端工程师");
        candidate.setCurrentCompany("某互联网公司");
        candidate.setJobIntent("Java 后端工程师");
        candidate.setSkills(json(List.of("Java", "Spring Boot", "MySQL", "Redis")));
        candidate.setResumeText("5 年 Java 后端经验，熟悉 Spring Boot、MySQL、Redis，做过招聘与交易系统。");
        candidate.setResumeVisibility("PRIVATE");
        candidate.setConsentAiAt(now);
        candidate.setConsentSearchAt(now);
        candidate.setCompleteness(80);
        candidate.setLastActiveAt(now);
        userMapper.insertCandidateProfile(candidate);

        CandidatePreference preference = new CandidatePreference();
        preference.setCandidateId(candidate.getId());
        preference.setExpectedTitles(json(List.of("Java 后端工程师", "后端开发工程师")));
        preference.setExpectedIndustries(json(List.of("互联网", "软件")));
        preference.setCities(json(List.of("杭州")));
        preference.setSalaryMin(20000);
        preference.setSalaryMax(35000);
        preference.setWorkModes(json(List.of("ONSITE", "HYBRID")));
        preference.setAcceptOutsourcing(true);
        preference.setAcceptDispatch(true);
        preference.setAcceptHeadhunter(true);
        preference.setExcludeCompanyIds("[]");
        userMapper.insertPreference(preference);

        List<Job> jobs = new ArrayList<>();
        jobs.add(createJob(xinghe, recruiter1, "Java 后端工程师",
                "负责招聘平台后端服务的设计与开发，参与高并发业务架构。",
                "熟悉 Java、Spring Boot、MySQL、Redis；3 年以上后端经验。",
                List.of("Java", "Spring Boot", "MySQL", "Redis"), "互联网", "杭州", "余杭区",
                "文一西路 999 号", "HYBRID", "DIRECT", xinghe.getName(), null, "COMPANY_OFFICE",
                20000, 30000, 14, 2, "本科", 3, 5, now, now, "ACTIVE"));
        jobs.add(createJob(xinghe, recruiter1, "前端开发工程师",
                "负责招聘产品的前端开发，使用 Vue 3 与 Element Plus。",
                "熟悉 Vue 3、JavaScript、Element Plus、工程化；2 年以上经验。",
                List.of("Vue 3", "JavaScript", "Element Plus", "Vite"), "互联网", "杭州", "余杭区",
                "文一西路 999 号", "HYBRID", "DIRECT", xinghe.getName(), null, "COMPANY_OFFICE",
                15000, 25000, 12, 1, "本科", 2, 4, now, now, "ACTIVE"));
        jobs.add(createJob(xinghe, recruiter1, "产品经理",
                "负责企业招聘产品的需求分析与方案设计。",
                "3 年以上 B 端产品经验，有招聘或 SaaS 经验优先。",
                List.of("B端产品", "需求分析", "SaaS"), "互联网", "杭州", "余杭区",
                "文一西路 999 号", "ONSITE", "DIRECT", xinghe.getName(), null, "COMPANY_OFFICE",
                18000, 26000, 12, 1, "本科", 3, 5, now.minusDays(50), now.minusDays(40), "DORMANT"));
        jobs.add(createJob(xinghe, recruiter1, "算法工程师",
                "负责招聘匹配推荐算法的设计与优化。",
                "熟悉推荐系统、机器学习、Python；有大模型应用经验优先。",
                List.of("Python", "推荐系统", "机器学习", "大模型"), "互联网", "杭州", "余杭区",
                "文一西路 999 号", "HYBRID", "DIRECT", xinghe.getName(), null, "COMPANY_OFFICE",
                30000, 45000, 14, 1, "硕士", 3, 6, now, now, "ACTIVE"));
        jobs.add(createJob(yunfan, recruiter2, "Java 开发工程师",
                "人力外包驻场岗位，劳动合同与云帆人力签订，在客户现场办公。",
                "熟悉 Java、Spring Boot、Oracle；可接受银行驻场。",
                List.of("Java", "Spring Boot", "Oracle"), "人力资源服务", "杭州", "滨江区",
                "江南大道 100 号客户现场", "ONSITE", "OUTSOURCING", yunfan.getName(), "某银行", "CLIENT_SITE",
                18000, 25000, 12, 3, "大专", 2, 5, now, now, "ACTIVE"));

        for (Job job : jobs) {
            outboxService.jobSync(job.getId());
        }
        Job firstJob = jobs.get(0);
        JobApplication application = new JobApplication();
        application.setJobId(firstJob.getId());
        application.setCandidateId(candidate.getId());
        application.setResumeSnapshot(buildSnapshot(candidate));
        application.setStatus("SUBMITTED");
        application.setSource("SEED");
        applicationMapper.insertApplication(application);
        Conversation conversation = conversationService.ensureConversation(firstJob.getId(), candidate.getId(),
                firstJob.getRecruiterId());
        conversationService.send(conversation.getId(), "你好，我对这个岗位很感兴趣，方便沟通吗？",
                new AuthUser(candidateUser.getId(), "CANDIDATE", candidate.getId(), null, null));
        for (Job job : jobs) {
            try {
                activityService.recalculate(job.getId());
            } catch (Exception e) {
                log.warn("Seed activity recalc failed for job {}: {}", job.getId(), e.getMessage());
            }
        }
        try {
            searchIndexService.reindexAll();
        } catch (Exception e) {
            log.warn("Seed reindex failed, Kafka outbox will continue syncing: {}", e.getMessage());
        }
        log.info("Seed data ready. admin=13800000000 candidate=13800000001 recruiter1=13800000002 recruiter2=13800000003 password={}",
                DEFAULT_PASSWORD);
    }

    private UserAccount createUser(String phone, String nickname, String type) {
        UserAccount user = new UserAccount();
        user.setPhone(phone);
        user.setPasswordHash(passwordEncoder.encode(DEFAULT_PASSWORD));
        user.setNickname(nickname);
        user.setUserType(type);
        user.setStatus("ACTIVE");
        userMapper.insertUser(user);
        return user;
    }

    private RecruiterProfile createRecruiter(UserAccount user, Company company, String realName,
                                             String jobTitle, LocalDateTime now) {
        RecruiterProfile recruiter = new RecruiterProfile();
        recruiter.setUserId(user.getId());
        recruiter.setCompanyId(company.getId());
        recruiter.setRealName(realName);
        recruiter.setJobTitle(jobTitle);
        recruiter.setWorkPhone(user.getPhone());
        recruiter.setIsCompanyAdmin(true);
        recruiter.setStatus("ACTIVE");
        recruiter.setLastEffectiveActionAt(now);
        companyMapper.insertRecruiter(recruiter);
        return recruiter;
    }

    private Job createJob(Company company, RecruiterProfile recruiter, String title, String description,
                          String requirements, List<String> skills, String industry, String city, String district,
                          String address, String workMode, String employmentType, String contractSigner,
                          String clientName, String workSiteType, int salaryMin, int salaryMax, int salaryMonths,
                          int headcount, String education, int experienceMin, int experienceMax,
                          LocalDateTime publishedAt, LocalDateTime lastEffectiveAt, String activityLevel) {
        Job job = new Job();
        job.setCompanyId(company.getId());
        job.setRecruiterId(recruiter.getId());
        job.setTitle(title);
        job.setPositionName(com.recruit.util.PositionCatalog.standardOrOther(title));
        job.setDescription(description);
        job.setRequirements(requirements);
        job.setSkills(json(skills));
        job.setIndustry(industry);
        job.setCity(city);
        job.setDistrict(district);
        job.setAddress(address);
        job.setWorkMode(workMode);
        job.setEmploymentType(employmentType);
        job.setDeclarationStatus("SELF_DECLARED");
        job.setContractSigner(contractSigner);
        job.setClientName(clientName);
        job.setWorkSiteType(workSiteType);
        job.setSalaryMin(salaryMin);
        job.setSalaryMax(salaryMax);
        job.setSalaryMonths(salaryMonths);
        job.setHeadcount(headcount);
        job.setEducation(education);
        job.setExperienceMin(experienceMin);
        job.setExperienceMax(experienceMax);
        job.setBenefits(json(List.of("五险一金", "带薪年假", "弹性工作")));
        job.setLifecycleStatus("PUBLISHED");
        job.setModerationStatus("NORMAL");
        job.setActivityLevel(activityLevel);
        job.setLastEffectiveActionAt(lastEffectiveAt);
        job.setLastRenewedAt(LocalDateTime.now());
        job.setExpiresAt(LocalDateTime.now().plusDays(45));
        job.setPublishedAt(publishedAt);
        job.setApplications30d(0);
        job.setHandledApplications30d(0);
        job.setInterviews30d(0);
        job.setSearchText(JobTexts.buildSearchText(title, job.getPositionName(), description, requirements,
                job.getSkills(), city, industry, company.getName()));
        jobMapper.insertJob(job);
        return job;
    }

    private String buildSnapshot(CandidateProfile profile) throws Exception {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("realName", profile.getRealName());
        snapshot.put("currentCity", profile.getCurrentCity());
        snapshot.put("education", profile.getEducation());
        snapshot.put("workYears", profile.getWorkYears());
        snapshot.put("jobIntent", profile.getJobIntent());
        snapshot.put("skills", objectMapper.readValue(profile.getSkills(), List.class));
        return objectMapper.writeValueAsString(snapshot);
    }

    private String json(List<String> values) {
        try {
            return objectMapper.writeValueAsString(values);
        } catch (Exception e) {
            return "[]";
        }
    }
}
