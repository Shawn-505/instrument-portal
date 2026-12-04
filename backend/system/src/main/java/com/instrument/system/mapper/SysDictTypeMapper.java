package com.instrument.system.mapper;

import java.util.List;
import com.instrument.common.core.domain.entity.SysDictType;

/**
 * 字典表 数据层
 * 
 * @author instrument
 */
public interface SysDictTypeMapper
{
    /**
     * 根据所有字典类型
     * 
     * @return 字典类型集合信息
     */
    public List<SysDictType> selectDictTypeAll();

}
