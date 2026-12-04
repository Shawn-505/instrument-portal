package com.instrument.framework.security.handle;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.instrument.common.constant.Constants;
import com.instrument.common.core.domain.model.LoginUser;
import com.instrument.common.utils.MessageUtils;
import com.instrument.common.utils.StringUtils;
import com.instrument.framework.manager.AsyncManager;
import com.instrument.framework.manager.factory.AsyncFactory;
import com.instrument.framework.web.service.TokenService;

/**
 * 自定义退出处理类 返回成功
 * 
 * @author instrument
 */
@Component
public class LogoutSuccessHandlerImpl
{
    @Autowired
    private TokenService tokenService;

    public void revoke(LoginUser loginUser)
    {
        if (StringUtils.isNotNull(loginUser))
        {
            String userName = loginUser.getUsername();
            // 删除用户缓存记录
            tokenService.delLoginUser(loginUser.getToken());
            // 记录用户退出日志
            AsyncManager.me().execute(AsyncFactory.recordLogininfor(userName, Constants.LOGOUT, MessageUtils.message("user.logout.success")));
        }
    }
}
