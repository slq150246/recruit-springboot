/*
 * 文件说明：MyBatis Mapper 接口：ModerationMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertViolation、findViolationByReportId、findViolationById、countConfirmedViolationsSince、revokeViolation、insertPenalty、findPenaltyById、countActivePenaltyByCompany、countPenalties、countActivePenalties、updatePenaltyStatus、expirePenalties、insertAppeal、findAppealById、countAppeals、resolveAppeal。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.Appeal;
import com.recruit.domain.Penalty;
import com.recruit.domain.Violation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface ModerationMapper {
    int insertViolation(Violation violation);

    Violation findViolationByReportId(Long reportId);

    Violation findViolationById(Long id);

    long countConfirmedViolationsSince(@Param("companyId") Long companyId, @Param("since") LocalDateTime since);

    int revokeViolation(@Param("id") Long id,
                        @Param("revokedBy") Long revokedBy,
                        @Param("revokedAt") LocalDateTime revokedAt);

    int insertPenalty(Penalty penalty);

    Penalty findPenaltyById(Long id);

    long countActivePenaltyByCompany(@Param("companyId") Long companyId, @Param("now") LocalDateTime now);

    List<Map<String, Object>> listPenaltiesByCompany(Long companyId);

    List<Map<String, Object>> listPenalties();

    List<Map<String, Object>> listPenaltiesPaged(@Param("companyName") String companyName,
                                                  @Param("companyId") Long companyId,
                                                  @Param("offset") int offset,
                                                  @Param("limit") int limit);

    long countPenalties(@Param("companyName") String companyName,
                        @Param("companyId") Long companyId);

    long countActivePenalties();

    int updatePenaltyStatus(@Param("id") Long id,
                            @Param("status") String status,
                            @Param("revokedBy") Long revokedBy,
                            @Param("revokedAt") LocalDateTime revokedAt);

    int expirePenalties(@Param("now") LocalDateTime now);

    int insertAppeal(Appeal appeal);

    Appeal findAppealById(Long id);

    List<Map<String, Object>> listAppeals(@Param("status") String status);

    List<Map<String, Object>> listAppealsPaged(@Param("status") String status,
                                               @Param("companyName") String companyName,
                                               @Param("companyId") Long companyId,
                                               @Param("offset") int offset,
                                               @Param("limit") int limit);

    long countAppeals(@Param("status") String status,
                      @Param("companyName") String companyName,
                      @Param("companyId") Long companyId);

    List<Map<String, Object>> listAppealsByCompany(Long companyId);

    int resolveAppeal(@Param("id") Long id,
                      @Param("status") String status,
                      @Param("resolvedBy") Long resolvedBy,
                      @Param("resolutionNote") String resolutionNote,
                      @Param("resolvedAt") LocalDateTime resolvedAt);
}
