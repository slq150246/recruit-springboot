/*
 * 文件说明：MyBatis Mapper 接口：DictionaryMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：listAll、listActive、findById、findByName、insert、update、deleteById。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.DictionaryOption;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface DictionaryMapper {

    List<DictionaryOption> listAll();

    List<DictionaryOption> listActive(@Param("optionType") String optionType);

    DictionaryOption findById(Long id);

    DictionaryOption findByName(@Param("optionType") String optionType, @Param("name") String name);

    int insert(DictionaryOption option);

    int update(DictionaryOption option);

    int deleteById(Long id);
}
