/*
 * 文件说明：MyBatis Mapper 接口：JobFavoriteMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertIgnore、delete、listJobIds、deleteByJob。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface JobFavoriteMapper {
    int insertIgnore(@Param("candidateId") Long candidateId, @Param("jobId") Long jobId);

    int delete(@Param("candidateId") Long candidateId, @Param("jobId") Long jobId);

    List<Long> listJobIds(@Param("candidateId") Long candidateId);

    int deleteByJob(@Param("jobId") Long jobId);
}
