/*
 * 文件说明：MyBatis Mapper 接口：ReportMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertReport、findById、updateAiOutcome、updateResolve、updatePendingSecondReview、updateSecondReview、countReports、countReportsFiltered、insertEvidence、updateEvidenceOcr、listResolvedReportIdsBefore、deleteEvidenceByReport。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.JobReport;
import com.recruit.domain.ReportEvidence;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface ReportMapper {
    int insertReport(JobReport report);

    JobReport findById(Long id);

    int updateAiOutcome(@Param("id") Long id,
                        @Param("status") String status,
                        @Param("aiConfidence") BigDecimal aiConfidence,
                        @Param("aiResult") String aiResult,
                        @Param("autoActioned") Boolean autoActioned,
                        @Param("humanReviewRequired") Boolean humanReviewRequired);

    int updateResolve(@Param("id") Long id,
                      @Param("status") String status,
                      @Param("resolutionAction") String resolutionAction,
                      @Param("resolutionNote") String resolutionNote,
                      @Param("resolvedBy") Long resolvedBy,
                      @Param("resolvedAt") LocalDateTime resolvedAt);

    int updatePendingSecondReview(@Param("id") Long id,
                                  @Param("note") String note,
                                  @Param("firstReviewerId") Long firstReviewerId,
                                  @Param("reviewedAt") LocalDateTime reviewedAt,
                                  @Param("violationType") String violationType);

    int updateSecondReview(@Param("id") Long id,
                           @Param("reviewerId") Long reviewerId,
                           @Param("reviewedAt") LocalDateTime reviewedAt,
                           @Param("note") String note);

    List<Map<String, Object>> listReports(@Param("status") String status,
                                          @Param("companyName") String companyName,
                                          @Param("companyId") Long companyId,
                                          @Param("jobName") String jobName,
                                          @Param("jobId") Long jobId,
                                          @Param("offset") int offset,
                                          @Param("limit") int limit);

    long countReports(@Param("status") String status);

    long countReportsFiltered(@Param("status") String status,
                              @Param("companyName") String companyName,
                              @Param("companyId") Long companyId,
                              @Param("jobName") String jobName,
                              @Param("jobId") Long jobId);

    List<Map<String, Object>> listMyReports(Long userId);

    int insertEvidence(ReportEvidence evidence);

    int updateEvidenceOcr(@Param("evidenceId") Long evidenceId, @Param("ocrText") String ocrText);

    List<Map<String, Object>> listEvidenceByReport(Long reportId);

    List<Long> listResolvedReportIdsBefore(LocalDateTime cutoff);

    int deleteEvidenceByReport(Long reportId);
}
