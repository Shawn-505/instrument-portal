package com.instrument.system.service;

import java.util.List;
import com.instrument.common.core.domain.entity.SysDictData;

/**
 * 字典 业务层
 * 
 * @author instrument
 */
public interface ISysDictTypeService
{
    /**
     * 根据字典类型查询字典数据
     * 
     * @param dictType 字典类型
     * @return 字典数据集合信息
     */
    public List<SysDictData> selectDictDataByType(String dictType);

    /**
     * 加载字典缓存数据
     */
    public void loadingDictCache();

}
