/*
 * 文件说明：MyBatis Mapper 接口：TeamHandoverMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：countJobsByRecruiter、countJobsByCompany、reassignJobs、reassignInterviews、reassignConversations。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TeamHandoverMapper {
    int countJobsByRecruiter(@Param("recruiterId") Long recruiterId);

    int countJobsByCompany(@Param("companyId") Long companyId);

    int reassignJobs(@Param("fromRecruiterId") Long fromRecruiterId,
                     @Param("toRecruiterId") Long toRecruiterId);

    int reassignInterviews(@Param("fromRecruiterId") Long fromRecruiterId,
                           @Param("toRecruiterId") Long toRecruiterId);

    int reassignConversations(@Param("fromRecruiterId") Long fromRecruiterId,
                              @Param("toRecruiterId") Long toRecruiterId);
}
