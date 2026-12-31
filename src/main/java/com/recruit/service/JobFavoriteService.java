/*
 * 文件说明：岗位收藏服务：收藏、取消收藏和收藏岗位列表。
 * 主要公开能力：favorite、unfavorite、ids、list。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.common.BizException;
import com.recruit.domain.Job;
import com.recruit.mapper.JobFavoriteMapper;
import com.recruit.mapper.JobMapper;
import com.recruit.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class JobFavoriteService {

    private final JobFavoriteMapper favoriteMapper;
    private final JobMapper jobMapper;

    public JobFavoriteService(JobFavoriteMapper favoriteMapper, JobMapper jobMapper) {
        this.favoriteMapper = favoriteMapper;
        this.jobMapper = jobMapper;
    }

    // 方法说明：favorite：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> favorite(AuthUser user, Long jobId) {
        Long candidateId = requireCandidateId(user);
        Job job = jobMapper.findJobById(jobId);
        if (job == null) {
            throw BizException.notFound("岗位不存在");
        }
        favoriteMapper.insertIgnore(candidateId, jobId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("jobId", jobId);
        result.put("favorite", true);
        return result;
    }

    // 方法说明：unfavorite：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    @Transactional
    public Map<String, Object> unfavorite(AuthUser user, Long jobId) {
        Long candidateId = requireCandidateId(user);
        favoriteMapper.delete(candidateId, jobId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("jobId", jobId);
        result.put("favorite", false);
        return result;
    }

    // 方法说明：ids：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public List<Long> ids(AuthUser user) {
        return favoriteMapper.listJobIds(requireCandidateId(user));
    }

    // 方法说明：list：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public List<Map<String, Object>> list(AuthUser user) {
        List<Long> ids = favoriteMapper.listJobIds(requireCandidateId(user));
        if (ids.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> cards = jobMapper.listCardsByIds(ids);
        Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
        for (Map<String, Object> card : cards) {
            Object id = card.get("jobId");
            if (id instanceof Number n) {
                byId.put(n.longValue(), card);
            }
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Long id : ids) {
            Map<String, Object> card = byId.get(id);
            if (card != null) {
                result.add(card);
            }
        }
        return result;
    }

    private Long requireCandidateId(AuthUser user) {
        if (user == null || user.candidateId() == null) {
            throw BizException.forbidden("仅求职者可操作收藏");
        }
        return user.candidateId();
    }
}
