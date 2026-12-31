/*
 * 文件说明：MyBatis Mapper 接口：AccountComplianceMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：deleteMessagesByCandidate、deleteConversationsByCandidate、deleteResumeVersionsByCandidate、deletePreferencesByCandidate、deleteFavoritesByCandidate、deleteNotificationsByUserId、deleteCandidateFeedbackByCandidate、deleteRecruiterMarksByCandidate、clearApplicationSnapshotsByCandidate、clearInterviewNotesByCandidate、deleteInterviewRemindersByCandidate、deleteInterviewReschedulesByCandidate、deleteUserConsent、deleteAuthState。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface AccountComplianceMapper {
    int deleteMessagesByCandidate(Long candidateId);

    int deleteConversationsByCandidate(Long candidateId);

    int deleteResumeVersionsByCandidate(Long candidateId);

    int deletePreferencesByCandidate(Long candidateId);

    int deleteFavoritesByCandidate(Long candidateId);

    int deleteNotificationsByUserId(Long userId);

    int deleteCandidateFeedbackByCandidate(Long candidateId);

    int deleteRecruiterMarksByCandidate(Long candidateId);

    int clearApplicationSnapshotsByCandidate(Long candidateId);

    int clearInterviewNotesByCandidate(Long candidateId);

    int deleteInterviewRemindersByCandidate(Long candidateId);

    int deleteInterviewReschedulesByCandidate(Long candidateId);

    int deleteUserConsent(Long userId);

    int deleteAuthState(Long userId);
}
