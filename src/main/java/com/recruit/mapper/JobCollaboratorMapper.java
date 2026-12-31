/*
 * 文件说明：MyBatis Mapper 接口：JobCollaboratorMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：isCollaborator、listRecruiterIdsByJob、listJobIdsByRecruiter、insertIgnore、deleteByJob、deleteByRecruiter。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface JobCollaboratorMapper {
    boolean isCollaborator(@Param("jobId") Long jobId, @Param("recruiterId") Long recruiterId);

    List<Long> listRecruiterIdsByJob(Long jobId);

    List<Long> listJobIdsByRecruiter(Long recruiterId);

    int insertIgnore(@Param("jobId") Long jobId, @Param("recruiterId") Long recruiterId,
                     @Param("createdByUserId") Long createdByUserId);

    int deleteByJob(Long jobId);

    int deleteByRecruiter(Long recruiterId);
}
