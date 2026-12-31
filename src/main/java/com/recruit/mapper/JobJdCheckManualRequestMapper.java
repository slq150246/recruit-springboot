/*
 * 文件说明：MyBatis Mapper 接口：JobJdCheckManualRequestMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：findByCheckId、insertRequest。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.JobJdCheckManualRequest;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface JobJdCheckManualRequestMapper {
    JobJdCheckManualRequest findByCheckId(Long checkId);

    int insertRequest(JobJdCheckManualRequest request);
}
