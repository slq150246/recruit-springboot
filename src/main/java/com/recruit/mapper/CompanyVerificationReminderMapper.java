/*
 * 文件说明：MyBatis Mapper 接口：CompanyVerificationReminderMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertReminderIgnore。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

@Mapper
public interface CompanyVerificationReminderMapper {
    int insertReminderIgnore(@Param("companyId") Long companyId,
                             @Param("reminderType") String reminderType,
                             @Param("cycleVerifiedAt") LocalDateTime cycleVerifiedAt);
}
