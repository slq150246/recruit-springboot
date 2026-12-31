/*
 * 文件说明：MyBatis Mapper 接口：InterviewRescheduleMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertReschedule、findById、findPendingByInterview、updateResolve。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.JobInterviewReschedule;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

@Mapper
public interface InterviewRescheduleMapper {
    int insertReschedule(JobInterviewReschedule reschedule);

    JobInterviewReschedule findById(Long id);

    JobInterviewReschedule findPendingByInterview(@Param("interviewId") Long interviewId);

    int updateResolve(@Param("id") Long id,
                      @Param("status") String status,
                      @Param("resolvedByUserId") Long resolvedByUserId,
                      @Param("resolvedAt") LocalDateTime resolvedAt);
}
