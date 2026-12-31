/*
 * 文件说明：MyBatis Mapper 接口：JobMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertJob、updateJob、findJobById、listPublishedJobs、listJobIdsByCompany、countJobs、countPublishedJobs、updateActivity、updateRecruiter、updateRenewal、updateLifecycle、publishJob、updateModeration、updateLastEffectiveAction、deleteJob。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.Job;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface JobMapper {
    int insertJob(Job job);

    int updateJob(Job job);

    Job findJobById(Long id);

    List<Map<String, Object>> listCardsByCompany(Long companyId);

    List<Map<String, Object>> listCardsByIds(@Param("ids") List<Long> ids);

    List<Map<String, Object>> listAllCards();

    List<Job> listPublishedJobs();

    List<Long> listJobIdsByCompany(Long companyId);

    long countJobs();

    long countPublishedJobs();

    int updateActivity(Job job);

    int updateRecruiter(@Param("id") Long id, @Param("recruiterId") Long recruiterId);

    int updateRenewal(@Param("id") Long id,
                      @Param("lastRenewedAt") LocalDateTime lastRenewedAt,
                      @Param("expiresAt") LocalDateTime expiresAt);

    int updateLifecycle(@Param("id") Long id,
                        @Param("status") String status,
                        @Param("closedAt") LocalDateTime closedAt);

    int publishJob(@Param("id") Long id,
                   @Param("now") LocalDateTime now,
                   @Param("expiresAt") LocalDateTime expiresAt);

    int updateModeration(@Param("id") Long id, @Param("status") String status);

    int updateLastEffectiveAction(@Param("id") Long id, @Param("time") LocalDateTime time);

    int deleteJob(@Param("id") Long id);
}
