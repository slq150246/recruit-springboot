/*
 * 文件说明：MyBatis Mapper 接口：CompanyInviteMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：findActiveByCompany、findByCode、insertInvite、markUsed、revokeActiveByCompany。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.CompanyInvite;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

@Mapper
public interface CompanyInviteMapper {
    CompanyInvite findActiveByCompany(Long companyId);

    CompanyInvite findByCode(String code);

    int insertInvite(CompanyInvite invite);

    int markUsed(@Param("id") Long id, @Param("usedByUserId") Long usedByUserId,
                 @Param("usedAt") LocalDateTime usedAt);

    int revokeActiveByCompany(Long companyId);
}
