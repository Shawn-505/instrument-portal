package com.instrument.web.contract;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiContractTest
{
    private static final Set<String> HTTP_METHODS = Set.of("get", "post", "put", "patch", "delete", "head", "options", "trace");
    private static final Set<String> ANONYMOUS_ADMIN = Set.of(
        "GET /api/admin/captchaImage", "POST /api/admin/login");
    private static final String JSON = "application/json";
    private static final Pattern PATH_PARAMETER = Pattern.compile("\\{([^/}]+)\\}");

    private static JsonNode spec;

    @BeforeAll
    static void loadSpecification() throws IOException
    {
        spec = readSpecification();
    }

    static JsonNode readSpecification() throws IOException
    {
        for (Path directory = Path.of("").toAbsolutePath(); directory != null; directory = directory.getParent())
        {
            Path file = directory.resolve("docs/instrument-portal.openapi.json");
            if (Files.isRegularFile(file))
            {
                return new ObjectMapper().readTree(file.toFile());
            }
        }
        throw new IllegalStateException("Cannot find docs/instrument-portal.openapi.json");
    }

    @ParameterizedTest(name = "OAS-01 {0} {1}")
    @MethodSource("operations")
    void eachOperationDeclaresSecurityAndResponse(String method, String route, JsonNode operation)
    {
        assertThat(operation.path("operationId").asText()).isNotBlank();
        boolean publicRoute = route.startsWith("/api/public/");
        assertThat(publicRoute || route.startsWith("/api/admin/")).as("route prefix").isTrue();
        if (publicRoute || ANONYMOUS_ADMIN.contains(method + " " + route))
        {
            assertThat(operation.path("security").isArray()).isTrue();
            assertThat(operation.path("security").size()).isZero();
        }
        else
        {
            JsonNode security = operation.has("security") ? operation.get("security") : spec.path("security");
            assertThat(security.size()).isEqualTo(1);
            assertThat(security.path(0).has("BearerAuth")).isTrue();
            assertThat(operation.path("responses").has("401")).isTrue();
        }

        var parameters = PATH_PARAMETER.matcher(route);
        while (parameters.find())
        {
            String name = parameters.group(1);
            assertThat(operation.path("parameters")).anyMatch(parameter ->
                "path".equals(parameter.path("in").asText()) &&
                name.equals(parameter.path("name").asText()) && parameter.path("required").asBoolean());
        }

        JsonNode success = operation.path("responses").path("200").path("content");
        assertThat(success.isObject()).isTrue();
        assertThat(success.size()).isPositive();
        if (success.has(JSON))
        {
            JsonNode body = success.path(JSON).path("schema");
            assertThat(values(body.path("required"))).contains("code", "msg", "data");
            assertThat(body.at("/properties/code/example").asInt()).isEqualTo(200);
        }
        else
        {
            success.elements().forEachRemaining(media ->
                assertThat(media.at("/schema/format").asText()).isEqualTo("binary"));
        }
    }

    @Test
    @DisplayName("OAS-02 操作 ID 唯一且本地引用存在")
    void referencesAndOperationIdsAreConsistent()
    {
        Set<String> ids = new HashSet<>();
        operations().forEach(operation -> {
            String id = ((JsonNode) operation.get()[2]).path("operationId").asText();
            assertThat(ids.add(id)).as("unique operationId %s", id).isTrue();
        });
        assertThat(ids).isNotEmpty();
        assertThat(spec.at("/components/securitySchemes/BearerAuth/scheme").asText()).isEqualTo("bearer");
        for (JsonNode ref : spec.findValues("$ref"))
        {
            assertThat(ref.asText()).startsWith("#/");
            assertThat(spec.at(ref.asText().substring(1)).isMissingNode()).as("reference %s", ref.asText()).isFalse();
        }
    }

    @Test
    @DisplayName("OAS-03 公开与管理分页分别使用固定和可选页大小")
    void paginationUsesDataArrayAndTopLevelTotal()
    {
        JsonNode publicList = operation("/api/public/products", "get");
        assertThat(publicList.path("parameters")).noneMatch(parameter -> "pageSize".equals(parameter.path("name").asText()));
        assertThat(parameter(publicList, "pageNum").path("default").asInt()).isEqualTo(1);
        assertThat(parameter(publicList, "pageNum").path("minimum").asInt()).isEqualTo(1);
        assertPageBody(publicList);

        for (String path : List.of("/api/admin/catalog/products", "/api/admin/visitor/messages",
            "/api/admin/system/user/list", "/api/admin/system/role/list"))
        {
            JsonNode adminList = operation(path, "get");
            JsonNode size = parameter(adminList, "pageSize");
            assertThat(values(size.path("enum"))).containsExactly("10", "20", "50");
            assertThat(size.path("default").asInt()).isEqualTo(10);
            assertPageBody(adminList);
        }
    }

    @Test
    @DisplayName("OAS-04 公开留言必须提供验证码和隐私同意")
    void messageSubmissionSchemaRequiresChallengeAndConsent()
    {
        JsonNode schema = spec.at("/components/schemas/SubmitMessage");
        assertThat(values(schema.path("required"))).containsExactlyInAnyOrder(
            "guestName", "phone", "content", "captchaId", "captchaCode", "privacyAccepted", "privacyVersion");
        assertThat(values(schema.at("/properties/privacyAccepted/enum"))).containsExactly("true");
        assertThat(schema.at("/properties/guestName/minLength").asInt()).isEqualTo(2);
        assertThat(schema.at("/properties/guestName/maxLength").asInt()).isEqualTo(20);
        assertThat(schema.at("/properties/content/minLength").asInt()).isEqualTo(10);
        assertThat(schema.at("/properties/content/maxLength").asInt()).isEqualTo(500);
    }

    @Test
    @DisplayName("OAS-05 留言重复、限流和依赖异常使用不同的响应")
    void submitErrorsAreMachineReadable()
    {
        JsonNode submit = operation("/api/public/messages", "post");
        assertReason(submit, "400", "CAPTCHA_INVALID");
        assertReason(submit, "400", "PRIVACY_VERSION_CHANGED");
        assertReason(submit, "409", "DUPLICATE_MESSAGE");
        assertReason(submit, "429", "RATE_LIMITED");
        assertThat(submit.at("/responses/429/headers/Retry-After/schema/minimum").asInt()).isEqualTo(1);
        assertThat(submit.at("/responses/503/$ref").asText()).isEqualTo("#/components/responses/Error503");
        assertThat(operation("/api/public/messages/captcha", "get")
            .at("/responses/200/headers/Cache-Control/schema/example").asText()).isEqualTo("no-store");
    }

    @Test
    @DisplayName("OAS-06 产品发布权限、并发版本和详情错误原因可区分")
    void publishAndPublicVisibilityHaveExplicitContracts()
    {
        JsonNode publish = operation("/api/admin/catalog/products/{id}/status", "put");
        assertThat(values(publish.path("x-permissions"))).containsExactlyInAnyOrder(
            "catalog:product:publish", "catalog:product:unpublish");
        assertThat(values(spec.at("/components/schemas/ProductStatusUpdate/required"))).containsExactlyInAnyOrder("status", "version");
        assertReason(publish, "409", "STALE_VERSION");
        assertReason(publish, "409", "INCOMPLETE_PRODUCT");
        JsonNode detail = operation("/api/public/products/{id}", "get");
        assertReason(detail, "404", "PRODUCT_UNPUBLISHED");
        assertReason(detail, "404", "CATEGORY_UNAVAILABLE");
    }

    @Test
    @DisplayName("OAS-07 文件上传声明图片用途和大小，留言导出声明双权限和 XLSX")
    void fileOperationsDeclareMediaAndPermissions()
    {
        JsonNode upload = operation("/api/admin/assets/images", "post");
        JsonNode fields = upload.at("/requestBody/content/multipart~1form-data/schema/properties");
        assertThat(fields.at("/file/format").asText()).isEqualTo("binary");
        assertThat(values(fields.at("/purpose/enum"))).containsExactlyInAnyOrder("CATEGORY_COVER", "PRODUCT_MAIN", "PRODUCT_DETAIL");
        assertThat(values(upload.at("/responses/200/content/application~1json/schema/properties/data/properties/contentType/enum")))
            .containsExactlyInAnyOrder("image/jpeg", "image/png");
        assertThat(upload.at("/responses/200/content/application~1json/schema/properties/data/properties/sizeBytes/maximum").asInt())
            .isEqualTo(5 * 1024 * 1024);
        assertThat(upload.path("responses").has("413")).isTrue();
        assertThat(upload.path("responses").has("415")).isTrue();

        JsonNode export = operation("/api/admin/visitor/messages/export", "post");
        assertThat(values(export.path("x-permissions"))).containsExactlyInAnyOrder("visitor:message:export", "visitor:message:contact");
        assertThat(export.at("/responses/200/content/application~1vnd.openxmlformats-officedocument.spreadsheetml.sheet/schema/format")
            .asText()).isEqualTo("binary");
    }

    private static Stream<Arguments> operations()
    {
        List<Arguments> found = new ArrayList<>();
        spec.path("paths").fields().forEachRemaining(path ->
            path.getValue().fields().forEachRemaining(entry -> {
                if (HTTP_METHODS.contains(entry.getKey()))
                {
                    found.add(Arguments.of(entry.getKey().toUpperCase(Locale.ROOT), path.getKey(), entry.getValue()));
                }
            }));
        return found.stream();
    }

    private static JsonNode operation(String path, String method)
    {
        return spec.path("paths").path(path).path(method);
    }

    private static JsonNode parameter(JsonNode operation, String name)
    {
        for (JsonNode parameter : operation.path("parameters"))
        {
            if (name.equals(parameter.path("name").asText()))
            {
                return parameter.path("schema");
            }
        }
        throw new AssertionError("Missing parameter: " + name);
    }

    private static List<String> values(JsonNode array)
    {
        List<String> values = new ArrayList<>();
        array.elements().forEachRemaining(value -> values.add(value.asText()));
        return values;
    }

    private static void assertPageBody(JsonNode operation)
    {
        JsonNode response = operation.at("/responses/200/content/application~1json/schema");
        assertThat(values(response.path("required"))).contains("data", "total");
        assertThat(response.at("/properties/data/type").asText()).isEqualTo("array");
        assertThat(response.at("/properties/total/minimum").asInt(-1)).isZero();
    }

    private static void assertReason(JsonNode operation, String status, String reason)
    {
        JsonNode example = operation.at("/responses/" + status + "/content/application~1json/examples/" + reason + "/value");
        assertThat(example.at("/data/reason").asText()).isEqualTo(reason);
        assertThat(example.path("code").asText()).isEqualTo(status);
    }
}
