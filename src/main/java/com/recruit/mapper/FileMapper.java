/*
 * 文件说明：MyBatis Mapper 接口：FileMapper。定义数据库读写方法，SQL 在 resources/mapper 下对应 XML 中。主要方法：insertFile、findFileById、findFilesByIds、listResumeFilesByOwner、deleteFile。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.mapper;

import com.recruit.domain.FileObject;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface FileMapper {
    int insertFile(FileObject file);

    FileObject findFileById(Long id);

    List<FileObject> findFilesByIds(@Param("ids") List<Long> ids);

    List<FileObject> listResumeFilesByOwner(Long ownerUserId);

    int deleteFile(Long id);
}
