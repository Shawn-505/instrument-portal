package com.instrument.system.service;

import java.util.List;
import com.instrument.system.domain.SysLogininfor;

/**
 * 系统访问日志情况信息 服务层
 * 
 * @author instrument
 */
public interface ISysLogininforService
{
    /**
     * 新增系统登录日志
     * 
     * @param logininfor 访问日志对象
     */
    public void insertLogininfor(SysLogininfor logininfor);

    /**
     * 查询系统登录日志集合
     * 
     * @param logininfor 访问日志对象
     * @return 登录记录集合
     */
    public List<SysLogininfor> selectLogininforList(SysLogininfor logininfor);
}
