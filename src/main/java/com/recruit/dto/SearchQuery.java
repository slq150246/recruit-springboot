/*
 * 文件说明：岗位搜索查询对象：关键词、城市、薪资、用工形式、工作方式、分页和排序等条件。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SearchQuery {
    private String keyword;
    private List<String> cities = new ArrayList<>();
    private List<String> industries = new ArrayList<>();
    private List<String> titles = new ArrayList<>();
    private Integer salaryMin;
    private Integer salaryMax;
    private boolean onlyDirect;
    private List<String> employmentTypes = new ArrayList<>();
    private List<String> excludedEmploymentTypes = new ArrayList<>();
    private List<Long> excludeCompanyIds = new ArrayList<>();
    private List<Long> excludeJobIds = new ArrayList<>();
    private boolean active7d;
    private boolean includeDormant;
    private List<String> workModes = new ArrayList<>();
    private List<String> companyTypes = new ArrayList<>();
    private boolean onlyVerified;
    private int page = 1;
    private int size = 20;
    private String sort = "latest";
    private List<String> boostSkills = new ArrayList<>();
    private List<String> boostTitles = new ArrayList<>();
}
