/*
 * 文件说明：MyBatis Mapper 接口：CandidateResumeVersionMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：listByCandidate、findByIdAndCandidate、findDefault、countByCandidate、insert、update、clearDefault、setDefault、deleteByIdAndCandidate、syncDefault、updateAttachment。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.CandidateResumeVersion;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface CandidateResumeVersionMapper {
    List<CandidateResumeVersion> listByCandidate(Long candidateId);

    CandidateResumeVersion findByIdAndCandidate(@Param("id") Long id, @Param("candidateId") Long candidateId);

    CandidateResumeVersion findDefault(Long candidateId);

    int countByCandidate(Long candidateId);

    int insert(CandidateResumeVersion version);

    int update(CandidateResumeVersion version);

    int clearDefault(Long candidateId);

    int setDefault(@Param("id") Long id, @Param("candidateId") Long candidateId);

    int deleteByIdAndCandidate(@Param("id") Long id, @Param("candidateId") Long candidateId);

    int syncDefault(@Param("candidateId") Long candidateId, @Param("structuredJson") String structuredJson,
                    @Param("resumeText") String resumeText, @Param("fileId") Long fileId);

    int updateAttachment(@Param("id") Long id, @Param("candidateId") Long candidateId,
                         @Param("fileId") Long fileId);
}
