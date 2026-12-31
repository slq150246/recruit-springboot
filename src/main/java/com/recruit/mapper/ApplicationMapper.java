/*
 * 文件说明：MyBatis Mapper 接口：ApplicationMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertApplication、findById、findByJobAndCandidate、updateStatus、markResponded、markViewed、withdraw、reapplyApplication、countByJob。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.JobApplication;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface ApplicationMapper {
    int insertApplication(JobApplication application);

    JobApplication findById(Long id);

    JobApplication findByJobAndCandidate(@Param("jobId") Long jobId, @Param("candidateId") Long candidateId);

    int updateStatus(@Param("id") Long id,
                     @Param("status") String status,
                     @Param("respondedAt") LocalDateTime respondedAt,
                     @Param("lastStatusAt") LocalDateTime lastStatusAt);

    int markResponded(@Param("jobId") Long jobId,
                      @Param("candidateId") Long candidateId,
                      @Param("respondedAt") LocalDateTime respondedAt);

    int markViewed(Long id);

    int withdraw(@Param("id") Long id, @Param("candidateId") Long candidateId);

    int reapplyApplication(@Param("id") Long id,
                           @Param("candidateId") Long candidateId,
                           @Param("resumeSnapshot") String resumeSnapshot,
                           @Param("source") String source);

    List<Map<String, Object>> listByCandidate(Long candidateId);

    List<Map<String, Object>> listByCompany(@Param("companyId") Long companyId, @Param("jobId") Long jobId);

    Map<String, Object> statsByJob(@Param("jobId") Long jobId, @Param("since") LocalDateTime since);

    long countByJob(@Param("jobId") Long jobId);
}
