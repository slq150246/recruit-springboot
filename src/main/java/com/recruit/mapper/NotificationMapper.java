/*
 * 文件说明：MyBatis Mapper 接口：NotificationMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertNotification、countUnread、markRead、markAllRead。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.Notification;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface NotificationMapper {
    int insertNotification(Notification notification);

    List<Map<String, Object>> listByUser(@Param("userId") Long userId, @Param("limit") int limit);

    long countUnread(Long userId);

    int markRead(@Param("id") Long id, @Param("userId") Long userId, @Param("now") LocalDateTime now);

    int markAllRead(@Param("userId") Long userId, @Param("now") LocalDateTime now);
}
