/*
 * 文件说明：MyBatis Mapper 接口：OutboxMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertOutbox、selectPending、markPublished、markFailed。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.OutboxEvent;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface OutboxMapper {
    int insertOutbox(OutboxEvent event);

    List<OutboxEvent> selectPending(@Param("limit") int limit);

    int markPublished(@Param("id") Long id);

    int markFailed(@Param("id") Long id, @Param("lastError") String lastError);
}
