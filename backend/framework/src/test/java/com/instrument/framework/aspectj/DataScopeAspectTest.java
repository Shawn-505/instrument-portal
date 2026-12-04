package com.instrument.framework.aspectj;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.aspectj.lang.JoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import com.instrument.common.annotation.DataScope;
import com.instrument.common.constant.Constants;
import com.instrument.common.core.domain.entity.SysRole;
import com.instrument.common.core.domain.entity.SysUser;
import com.instrument.common.core.domain.model.LoginUser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class DataScopeAspectTest
{
    private static final String LIST_PERMISSION = "system:user:list";
    private static final String KEY = DataScopeAspect.DATA_SCOPE;

    private final DataScopeAspect aspect = new DataScopeAspect();
    private final SysUser query = new SysUser();
    private final JoinPoint point = mock(JoinPoint.class);

    @BeforeEach
    void prepareQuery()
    {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        when(point.getArgs()).thenReturn(new Object[] { query });
        query.getParams().put(KEY, "external-param-marker");
    }

    @AfterEach
    void clearContext()
    {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @ParameterizedTest(name = "BASE-12 数据范围 {0}")
    @CsvSource({
        "1, ''",
        "2, 'WHERE role_id = 31'",
        "3, 'd.dept_id = 110'",
        "4, 'find_in_set( 110 , ancestors )'",
        "5, 'u.user_id = 20'"
    })
    void appliesCurrentRoleScope(String scope, String expected) throws Throwable
    {
        signIn(20L, role(31L, scope, "0", LIST_PERMISSION));

        String filter = applyScope();

        if (expected.isEmpty())
        {
            assertThat(filter).isEmpty();
        }
        else
        {
            assertThat(filter).startsWith(" AND (").contains(expected).doesNotContain("external-param-marker");
        }
    }

    @Test
    @DisplayName("BASE-13 合并授予当前操作的有效角色范围")
    void combinesOnlyApplicableRoleScopes() throws Throwable
    {
        signIn(20L,
            role(31L, Constants.Dept.DATA_SCOPE_CUSTOM, "0", LIST_PERMISSION),
            role(32L, Constants.Dept.DATA_SCOPE_CUSTOM, "0", LIST_PERMISSION),
            role(33L, Constants.Dept.DATA_SCOPE_SELF, "0", LIST_PERMISSION),
            role(34L, Constants.Dept.DATA_SCOPE_ALL, "1", LIST_PERMISSION),
            role(35L, Constants.Dept.DATA_SCOPE_ALL, "0", "system:user:edit"));

        assertThat(applyScope()).contains("role_id in (31,32)", " OR u.user_id = 20")
            .doesNotContain("external-param-marker", "34", "35");
    }

    @Test
    @DisplayName("BASE-14 没有适用角色时使用空数据范围")
    void missingPermissionDoesNotGrantUnfilteredQuery() throws Throwable
    {
        signIn(20L, role(31L, Constants.Dept.DATA_SCOPE_ALL, "0", "system:user:edit"));

        assertThat(applyScope()).contains("d.dept_id = 0").doesNotContain("external-param-marker");
    }

    @Test
    @DisplayName("停用或未知的角色配置不能放开数据范围")
    void invalidRoleSettingsDoNotGrantUnfilteredQuery() throws Throwable
    {
        signIn(20L, role(31L, "9", "0", LIST_PERMISSION),
            role(32L, Constants.Dept.DATA_SCOPE_ALL, "", LIST_PERMISSION));

        assertThat(applyScope()).contains("d.dept_id = 0");
    }

    @Test
    @DisplayName("BASE-15 管理员执行查询前清除外部传入的数据范围参数")
    void adminQueryClearsExternallySuppliedScope() throws Throwable
    {
        signIn(1L);

        assertThat(applyScope()).isEmpty();
    }

    private String applyScope() throws Throwable
    {
        DataScope settings = getClass().getDeclaredMethod("listUsers").getAnnotation(DataScope.class);
        aspect.doBefore(point, settings);
        return (String) query.getParams().get(KEY);
    }

    @DataScope(deptAlias = "d", userAlias = "u", permission = LIST_PERMISSION)
    private void listUsers()
    {
    }

    private static void signIn(long userId, SysRole... roles)
    {
        SysUser user = new SysUser(userId);
        user.setDeptId(110L);
        user.setRoles(Arrays.asList(roles));
        LoginUser principal = new LoginUser(userId, 110L, user, Set.of(LIST_PERMISSION));
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    private static SysRole role(long id, String scope, String status, String permission)
    {
        SysRole role = new SysRole(id);
        role.setDataScope(scope);
        role.setStatus(status);
        role.setPermissions(Set.of(permission));
        return role;
    }
}
