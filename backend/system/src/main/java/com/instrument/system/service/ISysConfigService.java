package com.instrument.system.service;


/**
 * 参数配置 服务层
 * 
 * @author instrument
 */
public interface ISysConfigService
{
    /**
     * 根据键名查询参数配置信息
     * 
     * @param configKey 参数键名
     * @return 参数键值
     */
    public String selectConfigByKey(String configKey);

    /**
     * 获取验证码开关
     * 
     * @return true开启，false关闭
     */
    public boolean selectCaptchaEnabled();

    /**
     * 加载参数缓存数据
     */
    public void loadingConfigCache();

}
