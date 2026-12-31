/*
 * 文件说明：当前请求用户快照：保存用户、角色、候选人/招聘者/企业 ID。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.security;

public record AuthUser(Long userId, String role, Long candidateId, Long recruiterId, Long companyId) {
}
