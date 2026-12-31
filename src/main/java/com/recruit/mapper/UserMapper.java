/*
 * 文件说明：MyBatis Mapper 接口：UserMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertUser、findUserByPhone、findUserById、countUsers、listAdminUserIds、countPlatformAccounts、updateLastLogin、updateCandidateLastActive、updateUserStatus、updatePassword、updateAuditorPermissions、anonymizeUser、insertUserConsent、findTokenInvalidBefore、upsertTokenInvalidBefore、insertCandidateProfile、findCandidateByUserId、findCandidateById、updateCandidateProfile、insertPreference、findPreferenceByCandidateId、updatePreference。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.CandidatePreference;
import com.recruit.domain.CandidateProfile;
import com.recruit.domain.UserAccount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface UserMapper {
    int insertUser(UserAccount user);

    UserAccount findUserByPhone(String phone);

    UserAccount findUserById(Long id);

    long countUsers();

    List<Long> listAdminUserIds();

    List<Map<String, Object>> listPlatformAccounts();

    List<Map<String, Object>> listPlatformAccountsPaged(@Param("userId") Long userId,
                                                         @Param("phone") String phone,
                                                         @Param("nickname") String nickname,
                                                         @Param("offset") int offset,
                                                         @Param("limit") int limit);

    long countPlatformAccounts(@Param("userId") Long userId,
                               @Param("phone") String phone,
                               @Param("nickname") String nickname);

    int updateLastLogin(@Param("id") Long id);

    int updateCandidateLastActive(@Param("id") Long candidateId);

    int updateUserStatus(@Param("id") Long id, @Param("status") String status);

    int updatePassword(@Param("id") Long id, @Param("passwordHash") String passwordHash);

    int updateAuditorPermissions(@Param("id") Long id, @Param("permissions") String permissions);

    int anonymizeUser(@Param("id") Long id, @Param("phone") String phone, @Param("nickname") String nickname);

    int insertUserConsent(@Param("userId") Long userId,
                          @Param("termsVersion") String termsVersion,
                          @Param("privacyVersion") String privacyVersion);

    Long findTokenInvalidBefore(Long userId);

    int upsertTokenInvalidBefore(@Param("userId") Long userId, @Param("epochMillis") Long epochMillis);

    int insertCandidateProfile(CandidateProfile profile);

    CandidateProfile findCandidateByUserId(Long userId);

    CandidateProfile findCandidateById(Long id);

    int updateCandidateProfile(CandidateProfile profile);

    int insertPreference(CandidatePreference preference);

    CandidatePreference findPreferenceByCandidateId(Long candidateId);

    int updatePreference(CandidatePreference preference);
}
