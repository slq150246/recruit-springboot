/*
 * 文件说明：MyBatis Mapper 接口：AuditMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertAudit、countRecent。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.AuditLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface AuditMapper {
    int insertAudit(AuditLog log);

    List<Map<String, Object>> listRecent(@Param("action") String action,
                                         @Param("targetType") String targetType,
                                         @Param("targetId") Long targetId,
                                         @Param("actorKeyword") String actorKeyword,
                                         @Param("detailKeyword") String detailKeyword,
                                         @Param("offset") int offset,
                                         @Param("limit") int limit);

    long countRecent(@Param("action") String action,
                     @Param("targetType") String targetType,
                     @Param("targetId") Long targetId,
                     @Param("actorKeyword") String actorKeyword,
                     @Param("detailKeyword") String detailKeyword);
}
