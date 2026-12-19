package cn.tolim.righthand.core.security.handle;

import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import cn.tolim.righthand.communal.core.service.TokenService;
import cn.tolim.righthand.communal.utils.MessageUtils;
import cn.tolim.righthand.communal.utils.ServletUtils;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.core.manager.AsyncManager;
import cn.tolim.righthand.core.manager.factory.AsyncFactory;
import cn.tolim.righthand.support.result.AjaxResult;
import com.alibaba.fastjson2.JSON;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;

@Configuration
public class LogoutSuccessHandlerImpl implements LogoutSuccessHandler {
    @Autowired
    private TokenService tokenService;

    @Override
    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException, ServletException {
        LoginUser loginUser = tokenService.getLoginUser(request);
        if (StringUtils.isNotNull(loginUser)) {
            String userName = loginUser.getUsername();
            tokenService.delLoginUser(loginUser.getToken());
            AsyncManager.me()
                    .execute(AsyncFactory.recordLogininfor(
                            userName, Constants.LOGOUT, MessageUtils.message("user.logout.success")));
        }
        ServletUtils.renderString(
                response, JSON.toJSONString(AjaxResult.success(MessageUtils.message("user.logout.success"))));
    }
}
