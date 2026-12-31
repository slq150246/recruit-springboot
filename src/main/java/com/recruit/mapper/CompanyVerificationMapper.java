/*
 * 文件说明：MyBatis Mapper 接口：CompanyVerificationMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertVerification、findLatestByCompany、findById、updateReview、updateAuthorization。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.CompanyVerification;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

@Mapper
public interface CompanyVerificationMapper {
    int insertVerification(CompanyVerification verification);

    CompanyVerification findLatestByCompany(Long companyId);

    CompanyVerification findById(Long id);

    int updateReview(@Param("id") Long id,
                     @Param("status") String status,
                     @Param("reviewerUserId") Long reviewerUserId,
                     @Param("reviewNote") String reviewNote,
                     @Param("reviewedAt") LocalDateTime reviewedAt);

    int updateAuthorization(@Param("id") Long id,
                            @Param("authorizationFileId") Long authorizationFileId,
                            @Param("authorizationName") String authorizationName,
                            @Param("note") String note);
}
