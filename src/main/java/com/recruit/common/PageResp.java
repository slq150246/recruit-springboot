/*
 * 文件说明：分页响应结构：items、total、page、size 等。
 * 主要公开能力：of。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.common;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResp<T> {
    private List<T> items;
    private long page;
    private long size;
    private long total;

    // 方法说明：of：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public static <T> PageResp<T> of(List<T> items, long page, long size, long total) {
        return new PageResp<>(items, page, size, total);
    }
}
