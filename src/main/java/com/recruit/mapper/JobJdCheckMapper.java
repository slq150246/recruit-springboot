/*
 * 文件说明：MyBatis Mapper 接口：JobJdCheckMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertCheck、findById、findLatestByJobAndHash、markRunning、markCompleted、markFailed、countRecentChecks、listPending、resetStaleRunning。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.JobJdCheck;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface JobJdCheckMapper {
    int insertCheck(JobJdCheck check);

    JobJdCheck findById(Long id);

    JobJdCheck findLatestByJobAndHash(@Param("jobId") Long jobId, @Param("contentHash") String contentHash);

    int markRunning(@Param("id") Long id, @Param("startedAt") LocalDateTime startedAt);

    int markCompleted(@Param("id") Long id,
                      @Param("source") String source,
                      @Param("result") String result,
                      @Param("declaredConflict") Boolean declaredConflict,
                      @Param("blockingCount") Integer blockingCount,
                      @Param("finishedAt") LocalDateTime finishedAt);

    int markFailed(@Param("id") Long id, @Param("errorMessage") String errorMessage,
                   @Param("finishedAt") LocalDateTime finishedAt);

    List<Map<String, Object>> listRecentChecks(@Param("status") String status,
                                               @Param("reviewState") String reviewState,
                                               @Param("companyName") String companyName,
                                               @Param("companyId") Long companyId,
                                               @Param("jobName") String jobName,
                                               @Param("jobId") Long jobId,
                                               @Param("offset") int offset,
                                               @Param("limit") int limit);

    long countRecentChecks(@Param("status") String status,
                           @Param("reviewState") String reviewState,
                           @Param("companyName") String companyName,
                           @Param("companyId") Long companyId,
                           @Param("jobName") String jobName,
                           @Param("jobId") Long jobId);

    List<JobJdCheck> listPending(@Param("limit") int limit);

    int resetStaleRunning(@Param("cutoff") LocalDateTime cutoff);
}
