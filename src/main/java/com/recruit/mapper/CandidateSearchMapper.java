/*
 * 文件说明：MyBatis Mapper 接口：CandidateSearchMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：countCandidates。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface CandidateSearchMapper {
    List<Map<String, Object>> searchCandidates(@Param("keyword") String keyword,
                                               @Param("city") String city,
                                               @Param("minWorkYears") Double minWorkYears,
                                               @Param("maxWorkYears") Double maxWorkYears,
                                               @Param("education") String education,
                                               @Param("skill") String skill,
                                               @Param("companyId") Long companyId,
                                               @Param("onlyFavorites") boolean onlyFavorites,
                                               @Param("offset") int offset,
                                               @Param("limit") int limit);

    long countCandidates(@Param("keyword") String keyword,
                         @Param("city") String city,
                         @Param("minWorkYears") Double minWorkYears,
                         @Param("maxWorkYears") Double maxWorkYears,
                         @Param("education") String education,
                         @Param("skill") String skill,
                         @Param("companyId") Long companyId,
                         @Param("onlyFavorites") boolean onlyFavorites);

    Map<String, Object> findSearchableCandidate(@Param("candidateId") Long candidateId,
                                                @Param("companyId") Long companyId);
}
