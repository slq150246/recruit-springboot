/*
 * 文件说明：MyBatis Mapper 接口：ConversationMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertConversation、findById、findByJobAndCandidate、updateLastMessage、backfillMissingConversations、listStaleConversationIds、deleteMessagesByConversationIds、deleteConversationsByIds。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.Conversation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface ConversationMapper {
    int insertConversation(Conversation conversation);

    Conversation findById(Long id);

    Conversation findByJobAndCandidate(@Param("jobId") Long jobId, @Param("candidateId") Long candidateId);

    int updateLastMessage(@Param("id") Long id, @Param("lastMessageAt") LocalDateTime lastMessageAt);

    List<Map<String, Object>> listForCandidate(@Param("candidateId") Long candidateId,
                                               @Param("userId") Long userId);

    List<Map<String, Object>> listForRecruiter(@Param("companyId") Long companyId,
                                               @Param("userId") Long userId);

    List<Map<String, Object>> listByCandidateAndCompany(@Param("candidateId") Long candidateId,
                                                        @Param("companyId") Long companyId);

    int backfillMissingConversations(@Param("cutoff") LocalDateTime cutoff);

    List<Long> listStaleConversationIds(@Param("cutoff") LocalDateTime cutoff,
                                        @Param("limit") int limit);

    int deleteMessagesByConversationIds(@Param("ids") List<Long> ids);

    int deleteConversationsByIds(@Param("ids") List<Long> ids);
}
