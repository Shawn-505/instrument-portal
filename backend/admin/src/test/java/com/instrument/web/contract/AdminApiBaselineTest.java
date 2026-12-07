package com.instrument.web.contract;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.google.code.kaptcha.Producer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import com.instrument.common.config.InstrumentConfig;
import com.instrument.common.constant.CacheConstants;
import com.instrument.common.constant.Constants;
import com.instrument.common.core.domain.entity.SysMenu;
import com.instrument.common.core.domain.entity.SysDept;
import com.instrument.common.core.domain.entity.SysRole;
import com.instrument.common.core.domain.entity.SysUser;
import com.instrument.common.core.domain.model.LoginUser;
import com.instrument.common.core.redis.RedisCache;
import com.instrument.common.exception.user.UserPasswordRetryLimitExceedException;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.framework.config.SecurityConfig;
import com.instrument.framework.security.filter.JwtAuthenticationTokenFilter;
import com.instrument.framework.security.handle.AuthenticationEntryPointImpl;
import com.instrument.framework.security.handle.LogoutSuccessHandlerImpl;
import com.instrument.framework.web.service.PermissionService;
import com.instrument.framework.web.service.AccountPasswordService;
import com.instrument.framework.web.service.SysLoginService;
import com.instrument.framework.web.service.SysPermissionService;
import com.instrument.framework.web.service.TokenService;
import com.instrument.system.domain.vo.RouterVo;
import com.instrument.system.domain.vo.UserRoleRow;
import com.instrument.system.mapper.SysUserMapper;
import com.instrument.system.mapper.SysMenuMapper;
import com.instrument.system.mapper.SysRoleMapper;
import com.instrument.system.service.ISysConfigService;
import com.instrument.system.service.ISysDeptService;
import com.instrument.system.service.ISysDictTypeService;
import com.instrument.system.service.ISysMenuService;
import com.instrument.system.service.ISysRoleService;
import com.instrument.system.service.ISysUserService;
import com.instrument.system.service.InitialPassword;
import com.instrument.system.service.impl.AdminUserService;
import com.instrument.system.service.impl.AdminRoleService;
import com.instrument.system.service.impl.AdminMenuService;
import com.instrument.system.service.impl.AdminDeptService;
import com.instrument.web.controller.common.CaptchaController;
import com.instrument.web.controller.api.AdminSessionController;
import com.instrument.web.controller.api.AdminUserController;
import com.instrument.web.controller.api.AdminUserSpreadsheet;
import com.instrument.web.controller.api.AdminAvatarController;
import com.instrument.web.controller.api.AdminRoleController;
import com.instrument.web.controller.api.AdminMenuController;
import com.instrument.web.controller.api.AdminDeptController;
import com.instrument.web.controller.api.CatalogCategoryController;
import com.instrument.web.controller.api.PortalAssetController;
import com.instrument.web.controller.api.CatalogProductController;
import com.instrument.web.controller.api.CatalogReadCache;
import com.instrument.web.controller.api.PublicMessageController;
import com.instrument.web.controller.api.AdminMessageController;
import com.instrument.web.controller.api.AdminLookupController;
import com.instrument.portal.service.MessageGate;
import com.instrument.portal.service.VisitorMessageService;
import com.instrument.portal.domain.VisitorMessage;
import com.instrument.portal.mapper.CatalogRevisionMapper;
import com.instrument.portal.service.CategoryService;
import com.instrument.portal.service.PortalAssetService;
import com.instrument.portal.service.ProductService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = { CaptchaController.class,
    AdminSessionController.class, AdminUserController.class, AdminAvatarController.class, AdminRoleController.class,
    AdminMenuController.class, AdminDeptController.class, CatalogCategoryController.class, PortalAssetController.class, CatalogProductController.class,
    PublicMessageController.class, AdminMessageController.class, AdminLookupController.class })
@Import({ SecurityConfig.class, JwtAuthenticationTokenFilter.class,
    AuthenticationEntryPointImpl.class, LogoutSuccessHandlerImpl.class, PermissionService.class,
    AccountPasswordService.class, AdminUserService.class, AdminUserSpreadsheet.class, InitialPassword.class,
    AdminRoleService.class, AdminMenuService.class, CatalogReadCache.class })
class AdminApiBaselineTest
{
    private static final String USER_LIST = "system:user:list";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private RequestMappingHandlerMapping requestMappings;

    @MockitoBean
    private SysLoginService loginService;
    @MockitoBean
    private TokenService tokenService;
    @MockitoBean
    private SysPermissionService permissions;
    @MockitoBean
    private ISysConfigService config;
    @MockitoBean
    private ISysMenuService menus;
    @MockitoBean
    private ISysUserService users;
    @MockitoBean
    private SysUserMapper userMapper;
    @MockitoBean
    private SysMenuMapper menuMapper;
    @MockitoBean
    private SysRoleMapper roleMapper;
    @MockitoBean
    private CategoryService categoryService;
    @MockitoBean
    private PortalAssetService portalAssets;
    @MockitoBean
    private ProductService productService;
    @MockitoBean
    private CatalogRevisionMapper catalogRevision;
    @MockitoBean
    private VisitorMessageService visitorMessages;
    @MockitoBean
    private MessageGate messageGate;
    @MockitoBean
    private ISysRoleService roles;
    @MockitoBean
    private ISysDeptService departments;
    @MockitoBean
    private AdminDeptService departmentManagement;
    @MockitoBean
    private ISysDictTypeService dictionaries;
    @MockitoBean
    private RedisCache redis;
    @MockitoBean(name = "captchaProducer")
    private Producer captchaProducer;
    @MockitoBean(name = "captchaProducerMath")
    private Producer captchaProducerMath;

    @AfterEach
    void clearPagination()
    {
        PageHelper.clearPage();
    }

    @Test
    @DisplayName("SYS-01 目标后台验证码支持匿名访问并返回契约结构")
    void gatewayCaptchaIsAnonymousAndNotCached() throws Exception
    {
        mvc.perform(get("/api/admin/captchaImage"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.data.captchaEnabled").value(false))
            .andExpect(jsonPath("$.captchaEnabled").doesNotExist());
    }

    @Test
    @DisplayName("SYS-01 管理端验证码请求过频时返回等待时间")
    void gatewayCaptchaLimitReturnsRetryAfter() throws Exception
    {
        when(redis.incrementWindow("admin_captcha_rate:127.0.0.1", 60)).thenReturn(31L);
        when(redis.getExpire("admin_captcha_rate:127.0.0.1")).thenReturn(24L);

        mvc.perform(get("/api/admin/captchaImage"))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().string("Retry-After", "24"))
            .andExpect(jsonPath("$.data.reason").value("RATE_LIMITED"));
    }

    @Test
    @DisplayName("OAS-08 每个 OpenAPI 操作在实际 MVC 应用中存在")
    void everyOpenApiOperationHasControllerMapping() throws Exception
    {
        var actual = requestMappings.getHandlerMethods().keySet();
        OpenApiContractTest.readSpecification().path("paths").fields().forEachRemaining(path ->
            path.getValue().fields().forEachRemaining(operation -> {
                if (operation.getValue().has("operationId"))
                {
                    RequestMethod method = RequestMethod.valueOf(operation.getKey().toUpperCase(Locale.ROOT));
                    org.junit.jupiter.api.Assertions.assertTrue(actual.stream().anyMatch(mapping ->
                        mapping.getPatternValues().contains(path.getKey()) && mapping.getMethodsCondition().getMethods().contains(method)),
                        method + " " + path.getKey());
                }
            }));
    }

    @Test
    @DisplayName("SYS-02 目标后台拒绝匿名访问时返回 HTTP 401")
    void gatewaySendsRealUnauthorizedStatus() throws Exception
    {
        mvc.perform(get("/api/admin/getInfo"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value(401))
            .andExpect(jsonPath("$.data.reason").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("SYS-02 目标登录返回嵌套令牌及强制改密标识")
    void gatewayLoginUsesContractResponse() throws Exception
    {
        when(loginService.loginSession("operator_test", "TestPass123!", null, null))
            .thenReturn(new SysLoginService.Session("new-session", true));

        mvc.perform(post("/api/admin/login").contentType(MediaType.APPLICATION_JSON).content("""
            {"username":"operator_test","password":"TestPass123!"}
            """))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.data.token").value("new-session"))
            .andExpect(jsonPath("$.data.mustChangePassword").value(true))
            .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    @DisplayName("SYS-02 登录锁定返回 HTTP 429 和剩余时间")
    void gatewayLoginReportsLockRemainingTime() throws Exception
    {
        when(loginService.loginSession("operator_test", "TestPass123!", null, null))
            .thenThrow(new UserPasswordRetryLimitExceedException(5, 10));
        when(redis.getExpire(CacheConstants.PWD_ERR_CNT_KEY + "operator_test")).thenReturn(75L);

        mvc.perform(post("/api/admin/login").contentType(MediaType.APPLICATION_JSON).content("""
            {"username":"operator_test","password":"TestPass123!"}
            """))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().string("Retry-After", "75"))
            .andExpect(jsonPath("$.data.reason").value("TOO_MANY_LOGIN_ATTEMPTS"));
    }

    @Test
    @DisplayName("SYS-03 管理员重置后旧会话返回 401")
    void changedAccountVersionInvalidatesOldSession() throws Exception
    {
        LoginUser session = authenticate(Set.of(USER_LIST));
        session.getUser().setSessionVersion(session.getSessionVersion() + 1);

        mvc.perform(get("/api/admin/getInfo").header("Authorization", "Bearer session-token"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.data.reason").value("UNAUTHENTICATED"));

        verify(tokenService).delLoginUser(session.getToken());
    }

    @Test
    @DisplayName("SYS-03 强制改密拦截两个入口，改密后旧令牌失效")
    void forcedPasswordChangeDoesNotAllowOtherOperations() throws Exception
    {
        LoginUser session = authenticate(Set.of(USER_LIST));
        SysUser user = session.getUser();
        user.setMustChangePassword(true);
        user.setPassword(SecurityUtils.encryptPassword("OldPass123!"));

        mvc.perform(get("/api/admin/getInfo").header("Authorization", "Bearer session-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.user.userId").value("20"))
            .andExpect(jsonPath("$.data.mustChangePassword").value(true))
            .andExpect(jsonPath("$.data.user.password").doesNotExist());
        mvc.perform(get("/api/admin/getRouters").header("Authorization", "Bearer session-token"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.data.reason").value("PASSWORD_CHANGE_REQUIRED"));

        when(users.changePassword(eq(20L), anyString(), eq(0L))).thenAnswer(invocation -> {
            String hash = invocation.getArgument(1);
            org.junit.jupiter.api.Assertions.assertTrue(SecurityUtils.matchesPassword("NewPass123!", hash));
            user.setSessionVersion(1L);
            user.setMustChangePassword(false);
            return 1;
        });
        mvc.perform(put("/api/admin/system/user/profile/updatePwd").header("Authorization", "Bearer session-token")
            .contentType(MediaType.APPLICATION_JSON).content("""
            {"oldPassword":"OldPass123!","newPassword":"NewPass123!"}
            """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200));
        mvc.perform(get("/api/admin/getInfo").header("Authorization", "Bearer session-token"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("SYS-06 停用后下一次请求失效")
    void disabledAccountInvalidatesExistingSession() throws Exception
    {
        LoginUser session = authenticate(Set.of(USER_LIST));
        session.getUser().setStatus("1");

        mvc.perform(get("/api/admin/getInfo").header("Authorization", "Bearer session-token"))
            .andExpect(status().isUnauthorized());

        verify(tokenService).delLoginUser(session.getToken());
    }

    @Test
    @DisplayName("SYS-08 目标用户列表输出 data 数组和字符串 ID")
    void gatewayListUsesContractPagination() throws Exception
    {
        LoginUser user = authenticate(Set.of(USER_LIST));
        Page<SysUser> rows = new Page<>(1, 10);
        rows.add(user.getUser());
        rows.setTotal(12);
        when(users.selectUserList(any(SysUser.class))).thenReturn(rows);
        when(userMapper.selectUserRoles(List.of(20L))).thenReturn(List.of(new UserRoleRow(20L, 22L, "运营")));

        mvc.perform(get("/api/admin/system/user/list").param("roleId", "22")
            .header("Authorization", "Bearer session-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200))
            .andExpect(jsonPath("$.data[0].userId").value("20"))
            .andExpect(jsonPath("$.data[0].roleNames[0]").value("运营"))
            .andExpect(jsonPath("$.total").value(12))
            .andExpect(jsonPath("$.rows").doesNotExist());
        verify(users).selectUserList(argThat(query -> Long.valueOf(22).equals(query.getRoleId())));
    }

    @Test
    @DisplayName("SYS-06 混合批次含本人时整个停用请求失败")
    void gatewayCannotBatchDisableCurrentUser() throws Exception
    {
        authenticate(Set.of("system:user:edit"));
        SysUser other = new SysUser(21L);
        other.setStatus("0");
        other.setDelFlag("0");
        when(users.selectUserById(21L)).thenReturn(other);
        when(userMapper.lockActiveUser(21L)).thenReturn(21L);

        mvc.perform(post("/api/admin/system/user/batch-disable")
            .header("Authorization", "Bearer session-token").contentType(MediaType.APPLICATION_JSON)
            .content("{\"ids\":[\"21\",\"20\"]}"))
            .andExpect(status().isConflict());

        verify(users, never()).updateUserStatus(any());
    }

    @Test
    @DisplayName("SYS-04 账号创建拒绝停用角色")
    void createUserRejectsDisabledRoles() throws Exception
    {
        authenticate(Set.of("system:user:add"));
        SysDept department = new SysDept();
        department.setStatus("0");
        when(departments.lockDept(110L)).thenReturn(department);
        SysRole role = new SysRole(2L);
        role.setStatus("1");
        when(roleMapper.lockRole(2L)).thenReturn(role);

        mvc.perform(post("/api/admin/system/user").header("Authorization", "Bearer session-token")
            .contentType(MediaType.APPLICATION_JSON).content("""
            {"userName":"fresh_operator","nickName":"Fresh Operator","password":"Strong123!",
             "deptId":"110","roleIds":["2"]}
            """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.data.reason").value("BAD_REQUEST"));

        verify(users, never()).insertUser(any());
    }

    @Test
    @DisplayName("SYS-05 已占用账号返回 409，不尝试写库")
    void createUserRejectsReservedLoginName() throws Exception
    {
        authenticate(Set.of("system:user:add"));
        SysDept department = new SysDept();
        department.setStatus("0");
        when(departments.lockDept(110L)).thenReturn(department);
        SysRole role = new SysRole(2L);
        role.setStatus("0");
        when(roleMapper.lockRole(2L)).thenReturn(role);
        when(users.checkUserNameUnique(any())).thenReturn(false);

        mvc.perform(post("/api/admin/system/user").header("Authorization", "Bearer session-token")
            .contentType(MediaType.APPLICATION_JSON).content("""
            {"userName":"reserved_name","nickName":"Reserved Name","password":"Strong123!",
             "deptId":"110","roleIds":["2"]}
            """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.data.reason").value("CONFLICT"));

        verify(users, never()).insertUser(any());
    }

    @Test
    @DisplayName("SYS-07 导入报告使用实际 Excel 行号")
    void spreadsheetReportsActualRowNumber() throws Exception
    {
        authenticate(Set.of("system:user:import"));
        byte[] template = mvc.perform(post("/api/admin/system/user/importTemplate")
            .header("Authorization", "Bearer session-token")).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(template));
                ByteArrayOutputStream output = new ByteArrayOutputStream())
        {
            workbook.getSheetAt(0).createRow(3).createCell(0).setCellValue("fixture_user");
            workbook.write(output);
            var file = new MockMultipartFile("file", "fixture.xlsx", "application/octet-stream", output.toByteArray());

            mvc.perform(multipart("/api/admin/system/user/importData").file(file)
                .header("Authorization", "Bearer session-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.failed").value(1))
                .andExpect(jsonPath("$.data.errors[0].row").value(4));
        }
        verify(users, never()).insertUser(any());
    }

    @Test
    @DisplayName("SYS-17 头像上传检查实际内容，伪装图片返回 415")
    void avatarRejectsMismatchedMedia() throws Exception
    {
        authenticate(Set.of("system:user:edit"));
        var file = new MockMultipartFile("file", "fake.png", "image/png", new byte[] {1, 2, 3});

        mvc.perform(multipart("/api/admin/assets/avatars").file(file).header("Authorization", "Bearer session-token"))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(jsonPath("$.data.reason").value("UNSUPPORTED_MEDIA"));
    }

    @Test
    @DisplayName("SYS-10 角色下拉只返回可分配启用选项和字符串 ID")
    void roleOptionsFilterDisabledAndBuiltInRoles() throws Exception
    {
        authenticate(Set.of("system:role:query"));
        SysRole active = new SysRole(2L);
        active.setRoleName("运营");
        active.setStatus("0");
        SysRole inactive = new SysRole(3L);
        inactive.setRoleName("已停用");
        inactive.setStatus("1");
        when(roles.selectRoleList(any())).thenReturn(List.of(active, inactive, new SysRole(1L)));

        mvc.perform(get("/api/admin/system/role/optionselect").header("Authorization", "Bearer session-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200))
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].roleId").value("2"));
    }

    @Test
    @DisplayName("SYS-13 自定义数据范围禁止缺少选定部门")
    void customRoleScopeRequiresDepartments() throws Exception
    {
        authenticate(Set.of("system:role:edit"));

        mvc.perform(put("/api/admin/system/role/dataScope").header("Authorization", "Bearer session-token")
            .contentType(MediaType.APPLICATION_JSON).content("""
            {"roleId":"2","dataScope":2}
            """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.data.reason").value("BAD_REQUEST"));

        verify(roles, never()).authDataScope(any());
    }

    @Test
    @DisplayName("SYS-14 菜单页缺少组件路径时返回参数错误")
    void pageMenuRequiresComponent() throws Exception
    {
        authenticate(Set.of("system:menu:add"));
        mvc.perform(post("/api/admin/system/menu").header("Authorization", "Bearer session-token")
            .contentType(MediaType.APPLICATION_JSON).content("""
            {"parentId":"0","menuName":"产品管理","menuType":"C","path":"products"}
            """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.data.reason").value("BAD_REQUEST"));

        verify(menus, never()).insertMenu(any());
    }

    @Test
    @DisplayName("SYS-10 角色创建为可选顺序和状态提供数据库所需缺省值")
    void roleCreationSuppliesRequiredPersistenceDefaults() throws Exception
    {
        authenticate(Set.of("system:role:add"));
        when(roles.checkRoleNameUnique(any())).thenReturn(true);
        when(roles.checkRoleKeyUnique(any())).thenReturn(true);
        when(roles.insertRole(any())).thenAnswer(invocation -> {
            SysRole role = invocation.getArgument(0);
            assertEquals(0, role.getRoleSort());
            assertEquals("0", role.getStatus());
            role.setRoleId(43L);
            return 1;
        });

        mvc.perform(post("/api/admin/system/role").header("Authorization", "Bearer session-token")
            .contentType(MediaType.APPLICATION_JSON).content("""
            {"roleName":"当前部门运营","roleKey":"test:operator","dataScope":3}
            """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value("43"));
    }

    @Test
    @DisplayName("SYS-16 菜单拖拽拒绝不完整的同级集合")
    void staleSiblingSetDoesNotMoveMenu() throws Exception
    {
        authenticate(Set.of("system:menu:edit"));
        SysMenu parent = menu(31L, 0L, "目录", "M");
        SysMenu first = menu(32L, 31L, "页面一", "C");
        SysMenu second = menu(33L, 31L, "页面二", "C");
        List<SysMenu> tree = List.of(parent, first, second);
        when(menuMapper.lockMenuTree()).thenReturn(tree);
        when(menus.selectMenuList(20L)).thenReturn(tree);

        mvc.perform(put("/api/admin/system/menu/32/position").header("Authorization", "Bearer session-token")
            .contentType(MediaType.APPLICATION_JSON).content("""
            {"targetParentId":"31","orderedIds":["32"]}
            """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.data.reason").value("CONFLICT"));

        verify(menuMapper, never()).writeMenuPosition(anyLong(), anyLong(), anyInt(), anyString());
    }

    @Test
    @DisplayName("PUB-01 官网分类树可匿名读取且返回数组")
    void publicCategoriesAreAnonymous() throws Exception
    {
        mvc.perform(get("/api/public/categories"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200))
            .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    @DisplayName("ASSET-01 产品图片上传检查真实媒体类型")
    void productImagesRejectFileWithFakeExtension() throws Exception
    {
        authenticate(Set.of("catalog:product:add"));
        var file = new MockMultipartFile("file", "fixture.jpg", "image/jpeg", new byte[] {1, 2, 3});
        mvc.perform(multipart("/api/admin/assets/images").file(file).param("purpose", "PRODUCT_MAIN")
                .header("Authorization", "Bearer session-token"))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(jsonPath("$.data.reason").value("UNSUPPORTED_MEDIA"));
    }

    @Test
    @DisplayName("PROD-04 发布权限不授予下架能力")
    void publishPermissionDoesNotAuthorizeUnpublish() throws Exception
    {
        authenticate(Set.of("catalog:product:publish"));
        mvc.perform(put("/api/admin/catalog/products/31/status").header("Authorization", "Bearer session-token")
            .contentType(MediaType.APPLICATION_JSON).content("""
            {"status":2,"version":1}
            """))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.data.reason").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("PUB-02 官网产品列表返回 data 数组及顶层 total")
    void publicProductListUsesPagedContract() throws Exception
    {
        when(productService.publicList(null, null, 1)).thenReturn(new ProductService.Page<>(List.of(), 0));
        mvc.perform(get("/api/public/products"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data").isArray())
            .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    @DisplayName("MSG-05 未同意隐私说明的匿名留言返回 400")
    void publicSubmissionRequiresPrivacyConsent() throws Exception
    {
        mvc.perform(post("/api/public/messages").contentType(MediaType.APPLICATION_JSON).content("""
            {"guestName":"测试访客","phone":"021-55550123","content":"请提供压力变送器的规格和报价。",
             "captchaId":"fixture","captchaCode":"A1B2C","privacyAccepted":false}
            """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.data.reason").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("VIS-01 留言详情仅向有联系方式权限的用户返回完整号码")
    void messageDetailStillMasksContact() throws Exception
    {
        authenticate(Set.of("visitor:message:query"));
        var message = new VisitorMessage(17, "测试访客", "ciphertext", "021****0123", null, null, null,
            "/contact", "127.0.0.1", "请提供产品规格和报价。", 0, null, null, null,
            null, LocalDateTime.of(2026, 12, 6, 12, 0));
        when(visitorMessages.detail(17)).thenReturn(message);

        mvc.perform(get("/api/admin/visitor/messages/17").header("Authorization", "Bearer session-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value("17"))
            .andExpect(jsonPath("$.data.deptId").doesNotExist())
            .andExpect(jsonPath("$.data.version").doesNotExist())
            .andExpect(jsonPath("$.data.privacyVersion").doesNotExist())
            .andExpect(jsonPath("$.data.maskedPhone").value("021****0123"))
            .andExpect(jsonPath("$.data.phone").doesNotExist())
            .andExpect(jsonPath("$.data.submitIp").doesNotExist());

        verify(visitorMessages, never()).revealPhone(any());
    }

    @Test
    void publicSubmissionAcceptsConsentWithoutPrivacyVersion() throws Exception
    {
        mvc.perform(post("/api/public/messages").contentType(MediaType.APPLICATION_JSON).content("""
            {"guestName":"测试访客","phone":"021-55550123","content":"请提供压力变送器的规格和报价。",
             "captchaId":"fixture","captchaCode":"A1B2C","privacyAccepted":true}
            """))
            .andExpect(status().isOk());
        verify(visitorMessages).submit(any(VisitorMessageService.Submission.class), eq("127.0.0.1"));
    }

    @Test
    void messageHandlingAcceptsIdsWithoutVersions() throws Exception
    {
        authenticate(Set.of("visitor:message:handle"));
        when(visitorMessages.handle(List.of(17L, 18L), 1, null, "operator_test")).thenReturn(2);

        mvc.perform(post("/api/admin/visitor/messages/batch-handle").header("Authorization", "Bearer session-token")
            .contentType(MediaType.APPLICATION_JSON).content("""
                {"items":[{"id":"17"},{"id":"18"}],"status":1}
                """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.affected").value(2));
    }

    @Test
    @DisplayName("VIS-02 没有联系方式权限的用户不能按电话检索")
    void listPermissionAloneDoesNotAllowPhoneSearch() throws Exception
    {
        authenticate(Set.of("visitor:message:list"));

        mvc.perform(get("/api/admin/visitor/messages").param("phone", "02155550123")
            .header("Authorization", "Bearer session-token"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.data.reason").value("FORBIDDEN"));

        verifyNoInteractions(visitorMessages);
    }

    @Test
    @DisplayName("VIS-06 仅有导出权限时不生成文件")
    void exportAlsoRequiresContactPermission() throws Exception
    {
        authenticate(Set.of("visitor:message:export"));

        mvc.perform(post("/api/admin/visitor/messages/export").header("Authorization", "Bearer session-token")
            .contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.data.reason").value("FORBIDDEN"));

        verifyNoInteractions(visitorMessages);
    }

    @Test
    @DisplayName("PUB-06 目录版本变化后不使用旧版本缓存")
    void catalogRevisionMovesReadsToNewCacheKey() throws Exception
    {
        when(catalogRevision.current()).thenReturn(1L, 2L);
        when(redis.getCacheObject("portal_catalog:1:categories"))
            .thenReturn("[{\"id\":\"1\",\"name\":\"旧分类\",\"nodeType\":\"C\",\"children\":[]}]");
        when(redis.getCacheObject("portal_catalog:2:categories")).thenThrow(new IllegalStateException("unavailable"));

        mvc.perform(get("/api/public/categories")).andExpect(jsonPath("$.data[0].name").value("旧分类"));
        mvc.perform(get("/api/public/categories")).andExpect(jsonPath("$.data.length()").value(0));

        verify(categoryService).publicTree();
    }

    private static SysMenu menu(long id, long parentId, String name, String type)
    {
        SysMenu node = new SysMenu();
        node.setMenuId(id);
        node.setParentId(parentId);
        node.setMenuName(name);
        node.setMenuType(type);
        node.setOrderNum(0);
        return node;
    }

    @ParameterizedTest(name = "SYS-01 验证码类型 {0}")
    @CsvSource({ "char, AXQ2, AXQ2, AXQ2", "math, 3+4=?@7, 3+4=?, 7" })
    void enabledCaptchaReturnsImageAndCachesAnswer(String type, String generated, String prompt, String answer)
        throws Exception
    {
        when(config.selectCaptchaEnabled()).thenReturn(true);
        Producer producer = "math".equals(type) ? captchaProducerMath : captchaProducer;
        when(producer.createText()).thenReturn(generated);
        when(producer.createImage(prompt)).thenReturn(new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB));
        InstrumentConfig config = new InstrumentConfig();
        String previousType = InstrumentConfig.getCaptchaType();
        config.setCaptchaType(type);
        try
        {
            String body = mvc.perform(get("/api/admin/captchaImage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.captchaEnabled").value(true))
                .andReturn().getResponse().getContentAsString();
            JsonNode captcha = json.readTree(body).path("data");
            String uuid = captcha.path("uuid").asText();
            assertFalse(uuid.isBlank());
            byte[] bytes = Base64.getDecoder().decode(captcha.path("img").asText());
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            assertEquals(4, image.getWidth());
            assertEquals(3, image.getHeight());
            verify(redis).setCacheObject(CacheConstants.CAPTCHA_CODE_KEY + uuid, answer,
                Constants.CAPTCHA_EXPIRATION, TimeUnit.MINUTES);
        }
        finally
        {
            config.setCaptchaType(previousType);
        }
    }

    @Test
    @DisplayName("SYS-02 已认证但没有列表权限时返回 HTTP 403")
    void authenticatedUserWithoutPermissionCannotListAccounts() throws Exception
    {
        authenticate(Set.of("system:user:edit"));

        mvc.perform(get("/api/admin/system/user/list").header("Authorization", "Bearer session-token"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.data.reason").value("FORBIDDEN"));

        verify(users, never()).selectUserList(any());
    }

    @Test
    @DisplayName("部门管理接口按权限码放行获权账号")
    void departmentManagementFollowsPermissionCodes() throws Exception
    {
        authenticate(Set.of("system:dept:list", "system:dept:add", "system:dept:edit"));
        String path = "/api/admin/system/dept";
        String department = """
            {"parentId":"0","deptName":"测试部门","orderNum":0}
            """;
        when(departmentManagement.tree()).thenReturn(List.of());
        when(departmentManagement.create(any(SysDept.class))).thenReturn(110L);
        when(departmentManagement.update(any(SysDept.class))).thenReturn(1);
        when(departmentManagement.changeStatus(110L, "1")).thenReturn(1);

        mvc.perform(get(path + "/tree").header("Authorization", "Bearer session-token"))
            .andExpect(status().isOk());
        mvc.perform(post(path).header("Authorization", "Bearer session-token")
                .contentType(MediaType.APPLICATION_JSON).content(department))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value("110"));
        mvc.perform(put(path + "/110").header("Authorization", "Bearer session-token")
                .contentType(MediaType.APPLICATION_JSON).content(department))
            .andExpect(status().isOk());
        mvc.perform(put(path + "/110/status").header("Authorization", "Bearer session-token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":1}"))
            .andExpect(status().isOk());
    }

    @Test
    @DisplayName("部门管理接口拒绝缺少对应权限的账号")
    void departmentManagementRejectsMissingPermissions() throws Exception
    {
        authenticate(Set.of("system:dept:list"));
        String path = "/api/admin/system/dept";
        String department = """
            {"parentId":"0","deptName":"测试部门","orderNum":0}
            """;
        when(departmentManagement.tree()).thenReturn(List.of());

        mvc.perform(get(path + "/tree").header("Authorization", "Bearer session-token"))
            .andExpect(status().isOk());
        mvc.perform(post(path).header("Authorization", "Bearer session-token")
                .contentType(MediaType.APPLICATION_JSON).content(department))
            .andExpect(status().isForbidden());
        mvc.perform(put(path + "/110").header("Authorization", "Bearer session-token")
                .contentType(MediaType.APPLICATION_JSON).content(department))
            .andExpect(status().isForbidden());
        mvc.perform(put(path + "/110/status").header("Authorization", "Bearer session-token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":1}"))
            .andExpect(status().isForbidden());
        verify(departmentManagement, never()).create(any());
        verify(departmentManagement, never()).update(any());
        verify(departmentManagement, never()).changeStatus(anyLong(), any());
    }

    @Test
    @DisplayName("SYS-02 菜单按当前用户转换为路由")
    void routesUseCurrentUserMenuTree() throws Exception
    {
        authenticate(Set.of(USER_LIST));
        List<SysMenu> tree = List.of(new SysMenu());
        RouterVo route = new RouterVo();
        route.setPath("/system");
        when(menus.selectMenuTreeByUserId(20L)).thenReturn(tree);
        when(menus.buildMenus(tree)).thenReturn(List.of(route));

        mvc.perform(get("/api/admin/getRouters").header("Authorization", "Bearer session-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].path").value("/system"));

        verify(menus).selectMenuTreeByUserId(20L);
    }

    private LoginUser authenticate(Set<String> granted)
    {
        SysUser user = new SysUser(20L);
        user.setUserName("operator_test");
        user.setNickName("测试运营");
        user.setStatus("0");
        user.setDelFlag("0");
        user.setDeptId(110L);
        user.setPassword("test-hash");
        LoginUser loginUser = new LoginUser(20L, 110L, user, granted);
        loginUser.setToken("session-id");
        when(tokenService.getLoginUser(any())).thenReturn(loginUser);
        when(users.selectUserById(20L)).thenReturn(user);
        when(permissions.getMenuPermission(user)).thenReturn(granted);
        return loginUser;
    }
}
