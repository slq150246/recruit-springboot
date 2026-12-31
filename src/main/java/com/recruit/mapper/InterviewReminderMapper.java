/*
 * 文件说明：MyBatis Mapper 接口：InterviewReminderMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertIgnore。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface InterviewReminderMapper {
    List<Map<String, Object>> findDue(@Param("from") LocalDateTime from,
                                      @Param("to") LocalDateTime to,
                                      @Param("reminderType") String reminderType);

    int insertIgnore(@Param("interviewId") Long interviewId,
                     @Param("reminderType") String reminderType,
                     @Param("scheduledAt") LocalDateTime scheduledAt);
}
