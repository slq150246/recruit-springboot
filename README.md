# 真聘 · AI 招聘平台 — 后端

> 一个面向真实招聘场景的模块化单体后端：把岗位真实性、活跃度、匹配、沟通、面试、内容治理和 AI 辅助放进同一套可追溯的业务闭环。

后端位于 `backend/`，默认端口：

```text
http://localhost:8080
```

前端地址：
```text
https://github.com/slq150246/recruit-vue3.git
```

当前实现状态：

- 岗位搜索使用 **规则匹配 + Elasticsearch 召回**
- 人才库使用 **MySQL 检索 + 规则匹配 + 活跃度衰减**
- AI 匹配推荐代码保留，但当前暂停
- 简历解析、岗位 JD 审核、营业执照 OCR、举报 AI 初审仍可使用 AI
- MySQL 是事实源，Redis 做临时状态，Kafka 做异步事件，Elasticsearch 做搜索索引

---

## 一、核心能力

### 1. 招聘业务主链路

```text
企业认证
  → 岗位草稿
  → 规则审核 + AI JD 审核
  → 发布岗位
  → 写入 Elasticsearch
  → 求职者搜索 / 投递
  → 自动创建会话与消息
  → 招聘者处理投递 / 约面
  → 面试、通知、撤回、重新投递
```

### 2. 内容治理

```text
举报
  → 证据保存
  → outbox
  → Kafka
  → AI 初审
  → 人工审核
  → 违规认定
  → 处罚阶梯
  → 申诉
```

### 3. AI 辅助

目前接入 AI 的能力：

- 简历文本解析
- PDF、DOCX、图片、扫描 PDF 简历解析
- 岗位 JD 合规审核
- 企业营业执照 OCR
- 举报证据 OCR
- 举报 AI 初审

当前**不启用**：

- 岗位搜索 AI 重排
- 人才库 AI 重排
- 岗位卡片生成式匹配理由

---

## 二、技术栈

| 层 | 实现 |
|---|---|
| 语言 | Java 17 |
| 框架 | Spring Boot 3.3.5 |
| Web | Spring MVC |
| 数据访问 | MyBatis 3 + XML Mapper |
| 数据库 | MySQL 8 |
| 缓存 | Redis |
| 搜索 | Elasticsearch 7.17，索引 `recruit_jobs` |
| 消息 | Kafka |
| 异步一致性 | MySQL `outbox_event` + 定时中继 |
| 安全 | Spring Security + JWT |
| 文件 | 服务器本地磁盘 + `file_object` 表 |
| AI | 本地 Ollama，或 OpenAI 兼容接口（如 DeepSeek） |
| 文档解析 | PDFBox、Apache POI |
| 构建 | Maven |
| 测试 | JUnit 5（当前有规则/活跃度/归一化回归测试） |

---

## 三、架构总览

```text
                       REST 请求
                          │
                          ▼
                 ┌─────────────────┐
                 │   Controller    │
                 └────────┬────────┘
                          │
                          ▼
                 ┌─────────────────┐
                 │     Service     │
                 │  规则 / 权限 /   │
                 │  事务 / 编排     │
                 └───┬─────┬───┬───┘
                     │     │   │
        ┌────────────┘     │   └────────────┐
        ▼                  ▼                ▼
     MySQL              Redis           Elasticsearch
     事实源             临时状态           岗位搜索
        │
        │ outbox_event
        ▼
      Kafka ─────────────► 异步消费者
        │                   ├─ 岗位索引同步
        │                   ├─ JD 审核
        │                   └─ 举报 AI 初审
        │
        └──────────────► 本地文件目录
                         AI 服务（Ollama / DeepSeek）
```

### 单机/模块化单体

当前后端不是多个微服务，而是一个 Spring Boot 应用内部按包分层：

```text
Controller → Service → Mapper → MySQL
```

异步任务通过 Kafka 和定时任务拆开，避免每个业务都挤在同一个同步线程链上。

---

## 四、目录结构

```text
backend/
├─ pom.xml
├─ README.md
├─ src/
│  ├─ main/
│  │  ├─ java/com/recruit/
│  │  │  ├─ RecruitApplication.java
│  │  │  ├─ common/          统一响应、异常、分页、密码策略
│  │  │  ├─ config/          Security、HTTP、Kafka、异步线程池
│  │  │  ├─ controller/      REST API
│  │  │  ├─ domain/          数据库实体
│  │  │  ├─ dto/             请求 DTO、搜索查询对象
│  │  │  ├─ kafka/           Kafka 消费者
│  │  │  ├─ mapper/          MyBatis Mapper 接口
│  │  │  ├─ security/        JWT、当前用户、认证过滤器
│  │  │  ├─ service/         业务服务
│  │  │  └─ util/            城市学历归一化、活跃度衰减、岗位目录等
│  │  └─ resources/
│  │     ├─ application.yml
│  │     ├─ db/schema.sql
│  │     └─ mapper/*.xml
│  └─ test/
│     └─ java/com/recruit/
│        ├─ service/
│        └─ util/
└─ target/                   Maven 构建产物
```

说明：

- `src/main/java` 下共有约 145 个 Java 源文件
- Mapper XML 位于 `src/main/resources/mapper`
- 数据库建表脚本位于 `src/main/resources/db/schema.sql`
- 项目根目录的 `tools/` 有一些测试数据生成和本地 Kafka 转发工具

---

## 五、分层职责

### 1. Controller 层

控制器只负责：

- 接收请求参数
- 从 `SecurityUtils` 获取当前用户
- 调用 Service
- 包装统一响应 `ApiResponse`
- 不在这里写复杂业务规则

当前控制器：

```text
AccountController
AdminController
AuthController
CandidateController
ConversationController
FileController
InterviewController
JobController
MetaController
NotificationController
RecruiterController
ReportController
```

### 2. Service 层

Service 承担：

- 权限校验
- 业务规则
- 参数和状态校验
- 事务边界
- 跨模块编排
- 发送通知、写 outbox、触发索引
- 把数据库数据转换为接口视图

主要服务按领域划分：

| 领域 | 服务 |
|---|---|
| 账号与认证 | `AuthService`、`AccountService`、`AccountComplianceService`、`SmsCodeService`、`LoginAttemptService`、`PlatformPermissionService` |
| 企业团队 | `CompanyTeamService`、`CompanyLicenseOcrService`、`CompanyVerificationExpiryService`、`CompanyVerificationReminderService` |
| 候选人 | `CandidateService`、`CandidateResumeService`、`CandidateReadinessService`、`ResumeSnapshotService`、`JobFavoriteService` |
| 岗位 | `JobService`、`JobAccessService`、`JobJdCheckService`、`JobAiService` |
| 搜索与匹配 | `JobSearchService`、`SearchIndexService`、`JobMatchingService`、`CandidateSearchService`、`ActivityService` |
| 沟通与面试 | `ConversationService`、`ConversationCleanupService`、`InterviewService`、`InterviewReminderService`、`NotificationService` |
| 内容治理 | `ReportService`、`ModerationService`、`AiReportService`、`ReportEvidenceOcrService`、`EvidenceRetentionService` |
| 后台 | `AdminService`、`DictionaryAdminService`、`DictionaryService`、`DictionaryMigrationService`、`AuditService` |
| 基础设施 | `FileStorageService`、`AiClient`、`OutboxService`、`OutboxRelay`、`DataSeeder` |

### 3. Mapper 层

- Mapper 接口位于 `com.recruit.mapper`
- SQL 位于 `src/main/resources/mapper/*.xml`
- 当前约 33 个 Mapper
- 负责数据库读写，不包含权限和业务判断

### 4. Domain 层

数据库实体，例如：

```text
UserAccount
CandidateProfile
CandidatePreference
CandidateResumeVersion
Company
CompanyVerification
RecruiterProfile
Job
JobApplication
Conversation
ChatMessage
JobInterview
JobReport
Penalty
Appeal
AiTask
OutboxEvent
```

Domain 类只承载字段和简单映射，业务规则集中在 Service。

### 5. Security 层

- `JwtService`：签发和解析 JWT
- `JwtAuthFilter`：每次请求解析 token、检查账号/招聘者状态
- `AuthUser`：当前用户快照
- `SecurityUtils`：获取当前登录用户

### 6. Config 层

- `SecurityConfig`：角色路由、JWT、CORS、异常 JSON
- `HttpClientConfig`：AI 和 Elasticsearch 的 RestClient
- `KafkaTopicConfig`：创建 Kafka topic
- `AsyncConfig`：JD 审核异步线程池

---

## 六、数据库

数据库使用 MySQL，当前共有 38 张业务表，按功能分组如下。

### 1. 账号与资料

```text
user_account
user_consent
user_auth_state
candidate_profile
candidate_resume_version
candidate_preference
recruiter_profile
```

### 2. 企业与认证

```text
company
company_verification
company_verification_assessment
company_verification_reminder
company_invite
```

### 3. 岗位与投递

```text
job
job_application
job_favorite
job_collaborator
```

### 4. 沟通与面试

```text
conversation
message
notification
recruiter_candidate_mark
job_interview
job_interview_reschedule
job_interview_reminder
```

### 5. 内容治理

```text
job_report
report_evidence
violation
penalty
appeal
```

### 6. AI 与基础设施

```text
job_jd_check
job_jd_check_manual_request
job_jd_check_admin_review
job_jd_check_confirmation
ai_task
file_object
outbox_event
audit_log
candidate_feedback
dictionary_option
```

### 7. 初始化方式

- 启动时执行 `db/schema.sql`
- 使用 `CREATE TABLE IF NOT EXISTS`，可重复启动
- `DictionaryMigrationService` 在启动时执行增量数据迁移
- 启动后会把 MySQL 岗位重新同步到 Elasticsearch
- 演示数据由 `DataSeeder` 写入

---

## 七、核心业务流程

### 1. 注册与登录

```text
手机号 + 密码 + 短信验证码
  → 校验参数和验证码
  → BCrypt 保存密码
  → 求职者创建 CandidateProfile
  → 招聘者创建 Company / RecruiterProfile
  → 登录签发 JWT
```

招聘者注册分两种：

- 企业管理员：创建公司
- 招聘 HR：使用企业邀请码加入现有公司，加入后状态为 PENDING，需要管理员激活

### 2. 企业认证

```text
上传营业执照
  → AI OCR
  → 统一社会信用代码校验
  → 风险评分
  → 低风险自动通过
  → 高风险/人力资源机构/随机抽检转人工
```

认证有效期一年，到期自动变为 `EXPIRED`。

### 3. 岗位创建与发布

岗位生命周期：

```text
DRAFT
REVIEWING
PUBLISHED
PAUSED
CLOSED
EXPIRED
```

审核状态：

```text
NORMAL
REJECTED
```

发布时：

```text
规则审核
  + AI JD 审核
```

都通过才可发布。不通过时进入人工复核路径。

### 4. 岗位搜索

```text
招聘者发布岗位
  → outbox_event
  → Kafka job-sync
  → SearchIndexService 写 ES
  → 求职者搜索
  → ES 召回
  → MySQL 回填完整岗位卡片
  → JobMatchingService 规则评分
  → 返回分页
```

Elasticsearch 不可用时，回退到 MySQL 基础搜索。

### 5. 投递

```text
候选人点击投递
  → 资料完整度校验
  → 岗位状态校验
  → 检查是否已投递
  → 生成当前简历版本快照
  → 插入或重新激活 job_application
  → 创建/复用会话
  → 自动发送问候语
  → 自动发送在线简历
  → 通知招聘者
```

同一候选人同一岗位：

- 只能保留一条 `job_application`
- 撤回后可以重新投递
- 重新投递复用原申请记录
- 撤回后聊天记录、简历快照仍保留

### 6. 人才库

```text
招聘者选择岗位
  → MySQL 查询候选人
  → 取候选人集合（最多 500 条进入内存计算）
  → 岗位核心相关性过滤
  → 规则匹配
  → 活跃度衰减
  → 按匹配度或最近活跃排序
  → 分页返回
```

当前规则：

- 候选人必须与岗位方向有真实证据
- 不能只因共享 MySQL、Redis 等通用技能进入
- 城市、最低学历、活跃度会参与推荐
- 超过 30 天未活跃的候选人不推荐

### 7. 消息

- 文本消息
- 在线简历消息
- 附件简历消息
- 索取附件简历
- 招聘者人工回复会更新岗位有效操作
- 候选人发送消息会刷新 `last_active_at`
- 前端消息页当前使用轮询，不是 WebSocket

### 8. 面试

状态：

```text
PROPOSED
CONFIRMED
DECLINED
CANCELED
COMPLETED
NO_SHOW
```

支持：

- 招聘者创建面试
- 候选人确认/拒绝
- 候选人申请改期
- 招聘者处理改期
- 面试前 24 小时和 1 小时提醒

### 9. 举报、处罚与申诉

```text
提交举报
  → 保存证据
  → outbox_event
  → Kafka report-triage
  → AI 初审
  → 管理员/审核员处理
  → 违规
  → 处罚
  → 申诉
```

处罚阶梯：

```text
1 / 3 / 7 / 15 / 30 天
第 6 次及以上永久限制，需要另一管理员/审核员复核
```

---

## 八、搜索与匹配

### 1. Elasticsearch

索引名：

```text
recruit_jobs
```

当前索引特性：

- 使用 CJK 分析器
- 支持关键词、城市、行业、薪资、用工形式、活动等过滤
- 没有向量字段，没有 embedding 语义召回

启动时由 `DictionaryMigrationService` 触发全量重建。

### 2. 规则匹配

当前岗位/候选人规则包含：

- 技能重合
- 当前/期望岗位方向
- 城市
- 薪资区间
- 用工形式接受度
- 工作方式
- 活跃度
- 回复率
- 经验年限
- 学历
- 企业认证

额外限制：

- 城市不匹配：匹配分最高 50
- 学历低于岗位要求：匹配分最高 75
- 候选人活跃度衰减：
  - 0-3 天：100%
  - 4-7 天：90%
  - 8-15 天：75%
  - 16-30 天：55%
  - 超过 30 天：隐藏
- 岗位活跃度同理：

  使用岗位最近有效操作时间计算，超过 30 天默认不进入搜索推荐。

- 学历筛选是“最低学历”：

  ```text
  初中及以下 1 < 高中 2 < 中专/中技 3 < 大专 4 < 本科 5 < 硕士 6 < 博士 7
  ```

### 3. AI 匹配当前状态

`JobMatchingService` 中仍保留：

- AI 重排逻辑
- AI 缓存逻辑
- 提示词
- `AiOptions` 参数覆盖
- Redis 缓存键

但以下调用当前被注释：

- `enrich()` 中的 AI 重排块
- `ruleMatchForJob()` 中的 AI 详情分融合块

因此当前所有岗位搜索和人才库都展示“规则匹配”。

---

## 九、AI 配置与使用

配置位于 `src/main/resources/application.yml`：

```yaml
app:
  ai:
    provider: ${AI_PROVIDER:ollama}
    base-url: ${AI_BASE_URL:http://192.168.1.2:11434}
    model: ${AI_MODEL:qwen4-256k:latest}
    api-key: ${DEEPSEEK_API_KEY:}
    timeout-seconds: ${AI_TIMEOUT_SECONDS:180}
    think: false
    num-ctx: ${AI_NUM_CTX:262144}
    num-predict: ${AI_NUM_PREDICT:2048}
    repeat-penalty: ${AI_REPEAT_PENALTY:1.1}
    repeat-last-n: ${AI_REPEAT_LAST_N:1024}
    max-resume-chars: ${AI_MAX_RESUME_CHARS:120000}
```

### 1. 使用本地 Ollama

```powershell
$env:AI_PROVIDER = 'ollama'
$env:AI_BASE_URL = 'http://192.168.1.2:11434'
$env:AI_MODEL = 'qwen4-256k:latest'
```

### 2. 使用 DeepSeek API

```powershell
$env:AI_PROVIDER = 'openai'
$env:AI_BASE_URL = 'https://api.deepseek.com'
$env:AI_MODEL = 'deepseek-chat'
$env:DEEPSEEK_API_KEY = 'sk-xxxxx'
```

注意：

- 只填 key 不会自动切换
- `AI_PROVIDER` 必须是 `openai` 才会走 OpenAI 兼容接口
- `AI_BASE_URL` 只填服务根地址，不要填完整的 `/chat/completions`
- `AI_MODEL` 必须是服务端真实模型名
- 当前视觉能力只支持本地 Ollama：
  - 简历图片/扫描 PDF
  - 营业执照 OCR
  - 举报证据图片 OCR
- 修改配置后需要重启后端，配置是在 `AiClient` 启动时注入的

---

## 十、异步机制

### 1. Outbox

业务事务先写 `outbox_event`，避免“数据库成功但 Kafka 没发出去”。

`OutboxRelay` 每 2 秒：

```text
读取最多 50 条 PENDING 事件
  → 按事件类型发送 Kafka
  → 成功标记 PUBLISHED
  → 失败标记 FAILED，等待下次处理
```

### 2. Kafka topic

| Topic | 消费者 | 作用 |
|---|---|---|
| `recruit.es.job-sync` | `JobSyncConsumer` | 岗位增量同步 ES |
| `recruit.ai.jd-check` | `JobJdCheckConsumer` | 岗位 JD AI 审核 |
| `recruit.ai.report-triage` | `ReportTriageConsumer` | 举报 AI 初审 |
| `recruit.dead-letter` | 预留 | 死信 |

当前开发环境 topic 为 1 分区 1 副本；生产应提高分区/副本。

### 3. 定时任务

| 任务 | 周期 |
|---|---|
| Outbox relay | 2 秒 |
| 岗位生命周期/活跃度 | 60 秒 |
| JD 审核补偿 | 8 秒 |
| 面试提醒 | 60 秒 |
| 处罚过期 | 60 秒 |
| 会话清理 | 6 小时 |
| 证据保留清理 | 6 小时 |
| 企业认证过期 | 10 分钟 |
| 企业认证到期提醒 | 1 小时 |

---

## 十一、安全设计

### 1. JWT

- 登录返回 JWT
- 前端通过 `Authorization: Bearer` 携带
- JWT 包含用户 ID、角色、候选人/招聘者/企业 ID
- 校验账号状态和招聘成员状态
- 密码修改、账号停用会更新 token 失效时间
- 默认 token 有效期 1440 分钟

### 2. 角色

```text
CANDIDATE
RECRUITER
ADMIN
AUDITOR
```

路由级别：

```text
/api/candidate/**    求职者
/api/recruiter/**    招聘者
/api/admin/**        管理员/审核员
/api/jobs/**         公共 GET
```

### 3. 审核员权限

审核员不等于管理员：

- 只允许访问被勾选的模块
- 典型模块：
  - 举报审核
  - 申诉处理
  - 企业认证
  - AI 检查
  - 审计日志
- 不能创建/管理平台账号
- 不能重建搜索索引或执行数据清理
- 不能停用自己
- 平台至少保留一个管理员

### 4. 其他

- 登录失败记录保存在 Redis
- 密码使用 BCrypt
- 短信验证码有 TTL 和冷却时间
- 证据和简历文件默认私有，下载走鉴权接口
- 举报证据达到保留期后清理
- 会话长期无沟通按配置清理

---

## 十二、文件存储

文件元数据和业务权限保存在 `file_object`，文件内容存放在服务器本地。

用途：

```text
RESUME
AVATAR
LOGO
EVIDENCE
COMPANY_LICENSE
COMPANY_AUTHORIZATION
OTHER
```

实现：

- 最大文件 20MB
- 按用途/日期/UUID 生成路径
- 保存 SHA-256
- 下载时校验文件归属或管理员权限
- Windows 根目录：`D:/files/recruit`
- Linux 根目录：`/home/files/recruit`

---

## 十三、主要 API 分组

### 认证与账号

```text
POST /api/auth/register
POST /api/auth/login
POST /api/auth/sms-code
POST /api/auth/password/reset
GET  /api/auth/me

PUT  /api/account/password
POST /api/account/delete
GET  /api/account/export
```

### 岗位

```text
GET /api/jobs
GET /api/jobs/{id}
```

### 求职者

```text
GET/PUT /api/candidate/profile
GET/PUT /api/candidate/resume
GET/POST /api/candidate/resumes
GET/PUT /api/candidate/resumes/{id}/document
POST /api/candidate/resume/parse

GET/PUT /api/candidate/preferences
POST /api/candidate/jobs/{jobId}/apply
POST /api/candidate/jobs/{jobId}/feedback
POST/DELETE /api/candidate/jobs/{jobId}/favorite
GET /api/candidate/applications
POST /api/candidate/applications/{id}/withdraw
```

### 招聘者

```text
GET/PUT /api/recruiter/company
GET/POST /api/recruiter/jobs
PUT /api/recruiter/jobs/{id}
POST /api/recruiter/jobs/{id}/publish
POST /api/recruiter/jobs/{id}/close    # reason 传 PAUSED 时表示暂停招聘
POST /api/recruiter/jobs/{id}/renew
DELETE /api/recruiter/jobs/{id}
GET /api/recruiter/candidates
GET /api/recruiter/candidates/{id}
POST /api/recruiter/candidates/{id}/invite
POST /api/recruiter/candidates/invite-batch
GET /api/recruiter/applications
POST /api/recruiter/applications/{id}/transition
```

### 会话与面试

```text
GET /api/conversations
GET /api/conversations/{id}/messages
POST /api/conversations/{id}/messages
POST /api/conversations/{id}/resume
POST /api/conversations/{id}/resume-attachment
POST /api/conversations/{id}/resume-request
GET /api/interviews
```

### 通知、举报、文件

```text
GET /api/notifications
POST /api/notifications/{id}/read
POST /api/reports
GET /api/reports/mine
POST /api/files
GET /api/files/{id}/content
```

### 后台

```text
GET /api/admin/dashboard
GET /api/admin/companies
POST /api/admin/companies/{id}/verify
GET /api/admin/reports
POST /api/admin/reports/{id}/resolve
GET /api/admin/appeals
POST /api/admin/appeals/{id}/resolve
GET /api/admin/jd-checks
GET /api/admin/users
GET /api/admin/audit-logs
```

完整接口设计见：

- `../docs/05-api-design.md`
- `../docs/03-system-architecture.md`

---

## 十四、启动方式

### 1. 前置服务

当前默认配置使用：

```text
MySQL       192.168.119.128:3306
Redis       192.168.119.128:6379
Elasticsearch 192.168.119.149:9200
Kafka       192.168.1.7:9092
Ollama AI   192.168.1.2:11434
```

配置均在 `application.yml` 中，可用环境变量覆盖。

### 2. 启动

```powershell
$env:JAVA_HOME = 'D:\ToolWork\java\java17\jdk-17.0.5'
cd D:\ToolWork\ai\jobPlatform\backend
mvn -q -DskipTests spring-boot:run
```

### 3. 健康检查

```text
GET http://localhost:8080/actuator/health
GET http://localhost:8080/api/meta/options
```

### 4. 前端地址

前端开发地址：

```text
http://127.0.0.1:5173
```

Vite 会把 `/api` 代理到 `http://localhost:8080`。

---

## 十五、测试

当前后端测试：

```text
backend/src/test/java
├─ com/recruit/service/JobMatchingServiceTest.java
├─ com/recruit/util/ActivityDecayTest.java
└─ com/recruit/util/LocationNormalizerTest.java
```

覆盖：

- Go 岗位拒绝 Java 候选人
- 候选人当前职位/技能与求职意向区分
- 测试岗位负例
- 算法岗位负例
- 城市不匹配上限
- 学历不足上限
- 活跃度 3/7/15/30 天边界
- 城市/学历归一化

运行：

```powershell
mvn -q -Dtest="JobMatchingServiceTest,ActivityDecayTest,LocationNormalizerTest" test
```

测试当前覆盖的是核心规则，**还需要继续补充**：

- Service 集成测试
- Kafka/Outbox 测试
- Elasticsearch 查询测试
- 数据库事务测试
- 高并发和压测

---

## 十六、开发约定

- Controller 不写复杂业务，只负责接口适配
- Service 负责业务规则和事务
- Mapper 只写 SQL，不做权限判断
- 写数据库前先完成权限和参数校验
- 改变岗位/投递/审核状态时同步写审计或 outbox
- 通知、索引同步、AI 任务尽量不要阻塞主请求
- 后续补充数据库变更时优先引入 Flyway/Liquibase
- AI 配置通过环境变量，不把真实 key 写入仓库

---

## 十七、当前边界与后续计划

### 已完成

- 账号/权限/JWT
- 企业认证与团队
- 岗位发布审核
- 岗位搜索与 MySQL 兜底
- 人才库与规则匹配
- 投递、会话、消息、撤回、重新投递
- 面试与提醒
- 举报、AI 初审、处罚、申诉
- 文件存储与证据清理
- Outbox + Kafka
- AI 简历解析、JD 审核、OCR
- 城市/学历归一化
- 活跃度衰减
- 详细中文代码注释

### 当前暂停

- AI 岗位推荐
- AI 人才库推荐
- embedding + reranker 方案

原因：

- 本地大模型资源有限
- 当前服务器 AI 计算已占用较高 CPU
- 实时每页调用大模型会造成延迟、排队和资源消耗
- 当前采用“规则匹配 + 活跃度”的稳定方案

### 后续建议

1. 引入独立对象存储，替代本地磁盘
2. 引入 Flyway 管理数据库版本
3. 增加 Service 集成测试和接口自动化测试
4. 将 Kafka topic 提升为多分区多副本
5. 视资源增加独立 GPU，或使用 API 做低频 AI 任务
6. 高流量时用 SSE/WebSocket 替代消息轮询
7. 后续再评估“embedding 离线计算 + reranker 后台重排”的方案

---

## 十八、相关文档

- [项目总览](../README.md)
- [产品与机制设计](../docs/01-product-design.md)
- [AI 设计](../docs/02-ai-design.md)
- [系统架构](../docs/03-system-architecture.md)
- [数据模型](../docs/04-data-model.md)
- [API 设计](../docs/05-api-design.md)
- [MVP 路线](../docs/06-mvp-roadmap.md)
- [PC 页面规范](../docs/07-pc-page-spec.md)
- [全流程测试报告](../docs/full-flow-test-report.md)

---

## 十九、一句话总结

> 后端不是简单的岗位 CRUD，而是一套把“真实岗位、活跃招聘者、可解释匹配、投递沟通、面试、举报治理和 AI 辅助”连接起来的招聘业务基础设施。
