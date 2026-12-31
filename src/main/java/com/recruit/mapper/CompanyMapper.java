/*
 * 文件说明：MyBatis Mapper 接口：CompanyMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertCompany、findCompanyById、countCompanies、countCompaniesFiltered、countPendingCompanies、updateVerification、updateProfile、findExpiredVerifiedCompanyIds、markExpired、insertRecruiter、findRecruiterByUserId、findRecruiterById、listRecruiterUserIdsByCompany、updateRecruiterEffective、updateRecruiterStatus、updateRecruiterAdmin、updateRecruiterCompany、countActiveAdmins、countActiveMembers、archiveCompany、anonymizeRecruiter。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.Company;
import com.recruit.domain.RecruiterProfile;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface CompanyMapper {
    int insertCompany(Company company);

    Company findCompanyById(Long id);

    List<Map<String, Object>> listCompanies();

    List<Map<String, Object>> listCompaniesPaged(@Param("companyName") String companyName,
                                                 @Param("companyId") Long companyId,
                                                 @Param("offset") int offset,
                                                 @Param("limit") int limit);

    long countCompanies();

    long countCompaniesFiltered(@Param("companyName") String companyName,
                                @Param("companyId") Long companyId);

    long countPendingCompanies();

    int updateVerification(@Param("id") Long id,
                           @Param("status") String status,
                           @Param("verifiedAt") LocalDateTime verifiedAt);

    int updateProfile(Company company);

    java.util.List<Long> findExpiredVerifiedCompanyIds(@Param("cutoff") LocalDateTime cutoff);

    int markExpired(@Param("cutoff") LocalDateTime cutoff);

    List<Map<String, Object>> listTeamMembers(Long companyId);

    List<Map<String, Object>> listCompaniesForRenewalReminder(@Param("from") LocalDateTime from,
                                                              @Param("to") LocalDateTime to);

    int insertRecruiter(RecruiterProfile recruiter);

    RecruiterProfile findRecruiterByUserId(Long userId);

    RecruiterProfile findRecruiterById(Long id);

    List<Long> listRecruiterUserIdsByCompany(Long companyId);

    int updateRecruiterEffective(@Param("id") Long id, @Param("time") LocalDateTime time);

    int updateRecruiterStatus(@Param("id") Long id, @Param("status") String status);

    int updateRecruiterAdmin(@Param("id") Long id, @Param("isCompanyAdmin") boolean isCompanyAdmin);

    int updateRecruiterCompany(@Param("id") Long id, @Param("companyId") Long companyId,
                               @Param("isCompanyAdmin") boolean isCompanyAdmin);

    int countActiveAdmins(@Param("companyId") Long companyId);

    int countActiveMembers(@Param("companyId") Long companyId);

    int archiveCompany(@Param("companyId") Long companyId);

    int anonymizeRecruiter(@Param("id") Long id);
}
