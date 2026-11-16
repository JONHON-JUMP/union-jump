package cn.jonhon.jump.module.system.service.auth;

import cn.hutool.core.util.ObjectUtil;
import cn.jonhon.jump.framework.common.enums.CommonStatusEnum;
import cn.jonhon.jump.framework.common.enums.UserTypeEnum;
import cn.jonhon.jump.framework.common.util.monitor.TracerUtils;
import cn.jonhon.jump.framework.common.util.object.BeanUtils;
import cn.jonhon.jump.framework.common.util.servlet.ServletUtils;
import cn.jonhon.jump.framework.common.util.validation.ValidationUtils;
import cn.jonhon.jump.framework.datapermission.core.annotation.DataPermission;
import cn.jonhon.jump.framework.security.core.LoginUser;
import cn.jonhon.jump.module.system.api.logger.dto.LoginLogCreateReqDTO;
import cn.jonhon.jump.module.system.api.sms.SmsCodeApi;
import cn.jonhon.jump.module.system.api.sms.dto.code.SmsCodeUseReqDTO;
import cn.jonhon.jump.module.system.api.social.dto.SocialUserBindReqDTO;
import cn.jonhon.jump.module.system.api.social.dto.SocialUserRespDTO;
import cn.jonhon.jump.module.system.controller.admin.auth.vo.*;
import cn.jonhon.jump.module.system.convert.auth.AuthConvert;
import cn.jonhon.jump.module.system.dal.dataobject.oauth2.OAuth2AccessTokenDO;
import cn.jonhon.jump.module.system.dal.dataobject.user.AdminUserDO;
import cn.jonhon.jump.module.system.enums.auth.LoginIdentityTypeEnum;
import cn.jonhon.jump.module.system.enums.logger.LoginLogTypeEnum;
import cn.jonhon.jump.module.system.enums.logger.LoginResultEnum;
import cn.jonhon.jump.module.system.enums.oauth2.OAuth2ClientConstants;
import cn.jonhon.jump.module.system.enums.sms.SmsSceneEnum;
import cn.jonhon.jump.module.system.service.logger.LoginLogService;
import cn.jonhon.jump.module.system.service.member.MemberService;
import cn.jonhon.jump.module.system.service.oauth2.OAuth2TokenService;
import cn.jonhon.jump.module.system.service.social.SocialUserService;
import cn.jonhon.jump.module.system.service.user.AdminUserService;
import cn.jonhon.jump.module.system.service.user.UserTempPasswordService;
import com.anji.captcha.model.common.ResponseModel;
import com.anji.captcha.model.vo.CaptchaVO;
import com.anji.captcha.service.CaptchaService;
import com.google.common.annotations.VisibleForTesting;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import javax.validation.Validator;
import java.util.Objects;

import static cn.jonhon.jump.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.jonhon.jump.framework.common.util.servlet.ServletUtils.getClientIP;
import static cn.jonhon.jump.module.system.enums.ErrorCodeConstants.*;

/**
 * Auth Service 实现类
 *
 * @author 中航光电
 */
@Service
@Slf4j
public class AdminAuthServiceImpl implements AdminAuthService {

    @Resource
    private AdminUserService userService;
    @Resource
    private UserTempPasswordService userTempPasswordService;
    @Resource
    private LoginLogService loginLogService;
    @Resource
    private OAuth2TokenService oauth2TokenService;
    @Resource
    private SocialUserService socialUserService;
    @Resource
    private MemberService memberService;
    @Resource
    private Validator validator;
    @Resource
    private CaptchaService captchaService;
    @Resource
    private SmsCodeApi smsCodeApi;

    /**
     * 验证码的开关，默认为 true
     */
    @Value("${jonhonjump.captcha.enable:true}")
    @Setter // 为了单测：开启或者关闭验证码
    private Boolean captchaEnable;

    @Override
    public AdminUserDO authenticate(String username, String password) {
        return authenticate(LoginIdentityTypeEnum.USERNAME, username, password);
    }

    private AdminUserDO authenticate(LoginIdentityTypeEnum identityType, String account, String password) {
        LoginIdentityTypeEnum resolvedType = identityType;
        AdminUserDO user;
        if (identityType == LoginIdentityTypeEnum.AUTO) {
            user = resolveUserByAccount(account);
            resolvedType = resolveLoginTypeByAccount(account, user);
        } else {
            user = getUserByIdentity(identityType, account);
        }
        final LoginLogTypeEnum logTypeEnum = resolveLoginLogType(resolvedType);
        if (user == null) {
            createLoginLog(null, account, logTypeEnum, LoginResultEnum.BAD_CREDENTIALS);
            throw exception(AUTH_LOGIN_BAD_CREDENTIALS);
        }
        // 原密码校验失败时兜底尝试限时代理授权的临时密码（未过期、未作废即放行）；
        // 用户本人密码不受影响，临时密码命中会单独记录使用次数，登录日志照常落库
        if (!userService.isPasswordMatch(password, user.getPassword())
                && !userTempPasswordService.matchesActivePassword(user.getId(), password)) {
            createLoginLog(user.getId(), account, logTypeEnum, LoginResultEnum.BAD_CREDENTIALS);
            throw exception(AUTH_LOGIN_BAD_CREDENTIALS);
        }
        if (CommonStatusEnum.isDisable(user.getStatus())) {
            createLoginLog(user.getId(), account, logTypeEnum, LoginResultEnum.USER_DISABLED);
            throw exception(AUTH_LOGIN_USER_DISABLED);
        }
        return user;
    }

    private AdminUserDO resolveUserByAccount(String account) {
        AdminUserDO user = userService.getUserByUsername(account);
        if (user != null) {
            return user;
        }
        user = userService.getUserByEmployeeNo(account);
        if (user != null) {
            return user;
        }
        return userService.getUserByDomainNo(account);
    }

    private LoginIdentityTypeEnum resolveLoginTypeByAccount(String account, AdminUserDO user) {
        if (user == null) {
            return LoginIdentityTypeEnum.USERNAME;
        }
        if (account.equals(user.getUsername())) {
            return LoginIdentityTypeEnum.USERNAME;
        }
        if (account.equals(user.getEmployeeNo())) {
            return LoginIdentityTypeEnum.EMPLOYEE;
        }
        if (account.equals(user.getDomainNo())) {
            return LoginIdentityTypeEnum.DOMAIN;
        }
        return LoginIdentityTypeEnum.USERNAME;
    }

    private AdminUserDO getUserByIdentity(LoginIdentityTypeEnum identityType, String account) {
        switch (identityType) {
            case EMPLOYEE:
                return userService.getUserByEmployeeNo(account);
            case DOMAIN:
                return userService.getUserByDomainNo(account);
            case USERNAME:
            default:
                return userService.getUserByUsername(account);
        }
    }

    private LoginLogTypeEnum resolveLoginLogType(LoginIdentityTypeEnum identityType) {
        switch (identityType) {
            case EMPLOYEE:
                return LoginLogTypeEnum.LOGIN_EMPLOYEE;
            case DOMAIN:
                return LoginLogTypeEnum.LOGIN_DOMAIN;
            case USERNAME:
            default:
                return LoginLogTypeEnum.LOGIN_USERNAME;
        }
    }

    @Override
    @DataPermission(enable = false)
    public AuthLoginRespVO login(AuthLoginReqVO reqVO) {
        // 校验验证码
        validateCaptcha(reqVO);

        // 使用账号密码，进行登录
        LoginIdentityTypeEnum identityType = LoginIdentityTypeEnum.of(reqVO.getLoginType());
        AdminUserDO user = authenticate(identityType, reqVO.getUsername(), reqVO.getPassword());
        LoginIdentityTypeEnum logIdentityType = identityType == LoginIdentityTypeEnum.AUTO
                ? resolveLoginTypeByAccount(reqVO.getUsername(), user) : identityType;

        // 如果 socialType 非空，说明需要绑定社交用户
        if (reqVO.getSocialType() != null) {
            socialUserService.bindSocialUser(new SocialUserBindReqDTO(user.getId(), getUserType().getValue(),
                    reqVO.getSocialType(), reqVO.getSocialCode(), reqVO.getSocialState()));
        }
        // 创建 Token 令牌，记录登录日志
        return createTokenAfterLoginSuccess(user.getId(), reqVO.getUsername(), resolveLoginLogType(logIdentityType));
    }

    @Override
    public void sendSmsCode(AuthSmsSendReqVO reqVO) {
        // 如果是重置密码场景，需要校验图形验证码是否正确
        if (Objects.equals(SmsSceneEnum.ADMIN_MEMBER_RESET_PASSWORD.getScene(), reqVO.getScene())) {
            ResponseModel response = doValidateCaptcha(reqVO);
            if (!response.isSuccess()) {
                throw exception(AUTH_REGISTER_CAPTCHA_CODE_ERROR, response.getRepMsg());
            }
        }

        // 登录场景，验证是否存在
        if (userService.getUserByMobile(reqVO.getMobile()) == null) {
            throw exception(AUTH_MOBILE_NOT_EXISTS);
        }
        // 发送验证码
        smsCodeApi.sendSmsCode(AuthConvert.INSTANCE.convert(reqVO).setCreateIp(getClientIP()));
    }

    @Override
    public AuthLoginRespVO smsLogin(AuthSmsLoginReqVO reqVO) {
        // 校验验证码
        smsCodeApi.useSmsCode(AuthConvert.INSTANCE.convert(reqVO, SmsSceneEnum.ADMIN_MEMBER_LOGIN.getScene(), getClientIP()));

        // 获得用户信息
        AdminUserDO user = userService.getUserByMobile(reqVO.getMobile());
        if (user == null) {
            throw exception(USER_NOT_EXISTS);
        }

        // 创建 Token 令牌，记录登录日志
        return createTokenAfterLoginSuccess(user.getId(), reqVO.getMobile(), LoginLogTypeEnum.LOGIN_MOBILE);
    }

    private void createLoginLog(Long userId, String username,
                                LoginLogTypeEnum logTypeEnum, LoginResultEnum loginResult) {
        // 插入登录日志
        LoginLogCreateReqDTO reqDTO = new LoginLogCreateReqDTO();
        reqDTO.setLogType(logTypeEnum.getType());
        reqDTO.setTraceId(TracerUtils.getTraceId());
        reqDTO.setUserId(userId);
        reqDTO.setUserType(getUserType().getValue());
        reqDTO.setUsername(username);
        reqDTO.setUserAgent(ServletUtils.getUserAgent());
        reqDTO.setUserIp(ServletUtils.getClientIP());
        reqDTO.setResult(loginResult.getResult());
        loginLogService.createLoginLog(reqDTO);
        // 更新最后登录时间
        if (userId != null && Objects.equals(LoginResultEnum.SUCCESS.getResult(), loginResult.getResult())) {
            userService.updateUserLogin(userId, ServletUtils.getClientIP());
        }
    }

    @Override
    public AuthLoginRespVO socialLogin(AuthSocialLoginReqVO reqVO) {
        // 使用 code 授权码，进行登录。然后，获得到绑定的用户编号
        SocialUserRespDTO socialUser = socialUserService.getSocialUserByCode(UserTypeEnum.ADMIN.getValue(), reqVO.getType(),
                reqVO.getCode(), reqVO.getState());
        if (socialUser == null || socialUser.getUserId() == null) {
            throw exception(AUTH_THIRD_LOGIN_NOT_BIND);
        }

        // 获得用户
        AdminUserDO user = userService.getUser(socialUser.getUserId());
        if (user == null) {
            throw exception(USER_NOT_EXISTS);
        }

        // 创建 Token 令牌，记录登录日志
        return createTokenAfterLoginSuccess(user.getId(), user.getUsername(), LoginLogTypeEnum.LOGIN_SOCIAL);
    }

    @VisibleForTesting
    void validateCaptcha(AuthLoginReqVO reqVO) {
        ResponseModel response = doValidateCaptcha(reqVO);
        // 校验验证码
        if (!response.isSuccess()) {
            // 创建登录失败日志（验证码不正确)
            createLoginLog(null, reqVO.getUsername(), LoginLogTypeEnum.LOGIN_USERNAME, LoginResultEnum.CAPTCHA_CODE_ERROR);
            throw exception(AUTH_LOGIN_CAPTCHA_CODE_ERROR, response.getRepMsg());
        }
    }

    private ResponseModel doValidateCaptcha(CaptchaVerificationReqVO reqVO) {
        // 如果验证码关闭，则不进行校验
        if (!captchaEnable) {
            return ResponseModel.success();
        }
        ValidationUtils.validate(validator, reqVO, CaptchaVerificationReqVO.CodeEnableGroup.class);
        CaptchaVO captchaVO = new CaptchaVO();
        captchaVO.setCaptchaVerification(reqVO.getCaptchaVerification());
        return captchaService.verification(captchaVO);
    }

    private AuthLoginRespVO createTokenAfterLoginSuccess(Long userId, String username, LoginLogTypeEnum logType) {
        // 插入登陆日志
        createLoginLog(userId, username, logType, LoginResultEnum.SUCCESS);
        // 单点登录：同账号同时仅允许一处在线，新登录踢掉旧会话（旧页面下次请求将 401 强制重新登录）
        oauth2TokenService.removeAccessToken(userId, getUserType().getValue());
        // 创建访问令牌
        OAuth2AccessTokenDO accessTokenDO = oauth2TokenService.createAccessToken(userId, getUserType().getValue(),
                OAuth2ClientConstants.CLIENT_ID_DEFAULT, null);
        // 构建返回结果
        AuthLoginRespVO respVO = BeanUtils.toBean(accessTokenDO, AuthLoginRespVO.class);
        respVO.setMustChangePassword(isMustChangePassword(accessTokenDO.getUserInfo()));
        return respVO;
    }

    private static boolean isMustChangePassword(java.util.Map<String, String> userInfo) {
        return userInfo != null && "true".equals(userInfo.get(LoginUser.INFO_KEY_MUST_CHANGE_PASSWORD));
    }

    @Override
    public AuthLoginRespVO refreshToken(String refreshToken) {
        OAuth2AccessTokenDO accessTokenDO = oauth2TokenService.refreshAccessToken(refreshToken, OAuth2ClientConstants.CLIENT_ID_DEFAULT);
        AuthLoginRespVO respVO = BeanUtils.toBean(accessTokenDO, AuthLoginRespVO.class);
        respVO.setMustChangePassword(isMustChangePassword(accessTokenDO.getUserInfo()));
        return respVO;
    }

    @Override
    public void logout(String token, Integer logType) {
        // 删除访问令牌
        OAuth2AccessTokenDO accessTokenDO = oauth2TokenService.removeAccessToken(token);
        if (accessTokenDO == null) {
            return;
        }
        // 删除成功，则记录登出日志
        createLogoutLog(accessTokenDO.getUserId(), accessTokenDO.getUserType(), logType);
    }

    private void createLogoutLog(Long userId, Integer userType, Integer logType) {
        LoginLogCreateReqDTO reqDTO = new LoginLogCreateReqDTO();
        reqDTO.setLogType(logType);
        reqDTO.setTraceId(TracerUtils.getTraceId());
        reqDTO.setUserId(userId);
        reqDTO.setUserType(userType);
        if (ObjectUtil.equal(getUserType().getValue(), userType)) {
            reqDTO.setUsername(getUsername(userId));
        } else {
            reqDTO.setUsername(memberService.getMemberUserMobile(userId));
        }
        reqDTO.setUserAgent(ServletUtils.getUserAgent());
        reqDTO.setUserIp(ServletUtils.getClientIP());
        reqDTO.setResult(LoginResultEnum.SUCCESS.getResult());
        loginLogService.createLoginLog(reqDTO);
    }

    private String getUsername(Long userId) {
        if (userId == null) {
            return null;
        }
        AdminUserDO user = userService.getUser(userId);
        return user != null ? user.getUsername() : null;
    }

    private UserTypeEnum getUserType() {
        return UserTypeEnum.ADMIN;
    }

    @Override
    public AuthLoginRespVO register(AuthRegisterReqVO registerReqVO) {
        // 1. 校验验证码
        validateCaptcha(registerReqVO);

        // 2. 校验用户名是否已存在
        Long userId = userService.registerUser(registerReqVO);

        // 3. 创建 Token 令牌，记录登录日志
        return createTokenAfterLoginSuccess(userId, registerReqVO.getUsername(), LoginLogTypeEnum.LOGIN_USERNAME);
    }

    @VisibleForTesting
    void validateCaptcha(AuthRegisterReqVO reqVO) {
        ResponseModel response = doValidateCaptcha(reqVO);
        // 验证不通过
        if (!response.isSuccess()) {
            throw exception(AUTH_REGISTER_CAPTCHA_CODE_ERROR, response.getRepMsg());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(AuthResetPasswordReqVO reqVO) {
        AdminUserDO userByMobile = userService.getUserByMobile(reqVO.getMobile());
        if (userByMobile == null) {
            throw exception(USER_MOBILE_NOT_EXISTS);
        }

        smsCodeApi.useSmsCode(new SmsCodeUseReqDTO()
                .setCode(reqVO.getCode())
                .setMobile(reqVO.getMobile())
                .setScene(SmsSceneEnum.ADMIN_MEMBER_RESET_PASSWORD.getScene())
                .setUsedIp(getClientIP())
        );

        userService.updateUserPassword(userByMobile.getId(), reqVO.getPassword());
    }
}
