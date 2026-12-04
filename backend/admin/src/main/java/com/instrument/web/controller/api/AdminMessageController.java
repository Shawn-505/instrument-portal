package com.instrument.web.controller.api;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.instrument.common.annotation.Log;
import com.instrument.common.core.domain.ApiPage;
import com.instrument.common.core.domain.ApiResponse;
import com.instrument.common.enums.BusinessType;
import com.instrument.common.exception.ApiException;
import com.instrument.common.utils.ApiIds;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.portal.domain.MessageQuery;
import com.instrument.portal.domain.VisitorMessage;
import com.instrument.portal.service.VisitorMessageService;
import com.instrument.portal.service.VisitorMessageService.VersionedId;

@RestController
@RequestMapping("/api/admin/visitor/messages")
public class AdminMessageController
{
    private static final Logger log = LoggerFactory.getLogger(AdminMessageController.class);
    private static final String CONTACT_PERMISSION = "visitor:message:contact";
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final List<String> SHEET_HEADERS = List.of("访客姓名", "联系电话", "公司", "咨询产品", "留言内容",
        "处理状态", "提交时间", "处理备注");

    private final VisitorMessageService messages;

    public AdminMessageController(VisitorMessageService messages)
    {
        this.messages = messages;
    }

    @ModelAttribute
    void disableCaching(HttpServletResponse response)
    {
        response.setHeader("Cache-Control", "no-store");
    }

    @GetMapping
    @PreAuthorize("@ss.hasPermi('visitor:message:list')")
    @Log(title = "查询留言列表", businessType = BusinessType.OTHER, isSaveRequestData = false, isSaveResponseData = false)
    public ApiPage<Summary> list(@Valid @ModelAttribute Filter filter,
        @RequestParam(defaultValue = "1") int pageNum, @RequestParam(defaultValue = "10") int pageSize)
    {
        if (pageNum < 1 || !List.of(10, 20, 50).contains(pageSize))
        {
            throw new ApiException(400, "BAD_REQUEST", "页码从 1 开始，每页支持 10、20 或 50 条");
        }
        var page = messages.list(toQuery(filter), pageNum, pageSize);
        return ApiPage.ok(page.rows().stream().map(Summary::from).toList(), page.total());
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('visitor:message:query')")
    @Log(title = "留言详情", businessType = BusinessType.OTHER, isSaveRequestData = false, isSaveResponseData = false)
    public ApiResponse<Detail> detail(@PathVariable String id)
    {
        VisitorMessage row = messages.detail(MessageQuery.scope(), ApiIds.parse(id));
        boolean contact = SecurityUtils.hasPermi(CONTACT_PERMISSION);
        return ApiResponse.ok(Detail.from(row, contact ? messages.revealPhone(row) : null, contact));
    }

    @PutMapping("/{id}/handling")
    @PreAuthorize("@ss.hasPermi('visitor:message:handle')")
    @Log(title = "处理留言", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    public ApiResponse<Map<String, Integer>> handle(@PathVariable String id, @Valid @RequestBody Handling request)
    {
        return affected(messages.handle(MessageQuery.scope(), List.of(new VersionedId(ApiIds.parse(id), request.version())),
            request.status(), request.handleRemark(), SecurityUtils.getUserId(), SecurityUtils.getUsername()));
    }

    @PostMapping("/batch-handle")
    @PreAuthorize("@ss.hasPermi('visitor:message:handle')")
    @Log(title = "批量处理留言", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    public ApiResponse<Map<String, Integer>> batchHandle(@Valid @RequestBody BatchHandling request)
    {
        List<Long> ids = ApiIds.parseDistinct(request.items().stream().map(Item::id).toList());
        List<VersionedId> targets = new java.util.ArrayList<>();
        for (int i = 0; i < ids.size(); i++)
        {
            targets.add(new VersionedId(ids.get(i), request.items().get(i).version()));
        }
        return affected(messages.handle(MessageQuery.scope(), targets, request.status(), request.handleRemark(),
            SecurityUtils.getUserId(), SecurityUtils.getUsername()));
    }

    @PostMapping("/batch-delete")
    @PreAuthorize("@ss.hasPermi('visitor:message:remove')")
    @Log(title = "删除留言", businessType = BusinessType.DELETE, isSaveRequestData = false)
    public ApiResponse<Map<String, Integer>> delete(@Valid @RequestBody BatchDelete request)
    {
        return affected(messages.delete(MessageQuery.scope(), ApiIds.parseDistinct(request.ids()), SecurityUtils.getUsername()));
    }

    @PostMapping("/export")
    @PreAuthorize("@ss.hasPermi('visitor:message:export')")
    @Log(title = "导出访客留言", businessType = BusinessType.EXPORT, isSaveRequestData = false, isSaveResponseData = false)
    public void export(@Valid @RequestBody Filter filter, HttpServletResponse response) throws IOException
    {
        requireContact();
        List<VisitorMessage> rows = messages.export(toQuery(filter));
        try (SXSSFWorkbook workbook = new SXSSFWorkbook())
        {
            var sheet = workbook.createSheet("访客留言");
            writeRow(sheet.createRow(0), SHEET_HEADERS);
            int index = 1;
            for (VisitorMessage row : rows)
            {
                writeRow(sheet.createRow(index++), java.util.Arrays.asList(row.guestName(), messages.revealPhone(row),
                    row.company(), row.productName(), row.content(), stateLabel(row.status()),
                    timestamp(row.createTime()).toString(), row.handleRemark()));
            }
            AdminUserController.attachment(response, "messages.xlsx");
            workbook.write(response.getOutputStream());
        }
        log.info("留言导出 actor={} rows={} status={} dates={}/{} guestFilter={} phoneFilter={} productFilter={}",
            SecurityUtils.getUserId(), rows.size(), filter.status(), filter.startDate(), filter.endDate(),
            filter.guestName() != null, filter.phone() != null, filter.productName() != null);
    }

    private void writeRow(Row row, List<String> values)
    {
        for (int column = 0; column < values.size(); column++)
        {
            row.createCell(column).setCellValue(values.get(column));
        }
    }

    private String stateLabel(int status)
    {
        return switch (status)
        {
            case 1 -> "已处理";
            case 2 -> "已忽略";
            default -> "待处理";
        };
    }

    private MessageQuery toQuery(Filter filter)
    {
        if (filter.startDate() != null && filter.endDate() != null && filter.startDate().isAfter(filter.endDate()))
        {
            throw new ApiException(400, "BAD_REQUEST", "开始日期不能晚于结束日期");
        }
        String lookup = null;
        if (filter.phone() != null && !filter.phone().isBlank())
        {
            requireContact();
            lookup = messages.phoneLookup(filter.phone());
        }
        return new MessageQuery(filter.guestName(), lookup, filter.productName(), filter.status(), day(filter.startDate()),
            day(filter.endDate() == null ? null : filter.endDate().plusDays(1)));
    }

    private void requireContact()
    {
        if (!SecurityUtils.hasPermi(CONTACT_PERMISSION))
        {
            throw new ApiException(403, "FORBIDDEN", "需要联系方式查看权限");
        }
    }

    private static LocalDateTime day(LocalDate date)
    {
        return date == null ? null : date.atStartOfDay(BUSINESS_ZONE).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private static OffsetDateTime timestamp(LocalDateTime time)
    {
        return time == null ? null : time.atOffset(ZoneOffset.UTC).atZoneSameInstant(BUSINESS_ZONE).toOffsetDateTime();
    }

    private static String stringId(Long id)
    {
        return id == null ? null : id.toString();
    }

    private static String summary(String content)
    {
        return content.substring(0, content.offsetByCodePoints(0, Math.min(100, content.codePointCount(0, content.length()))));
    }

    private static ApiResponse<Map<String, Integer>> affected(int count)
    {
        return ApiResponse.ok(Map.of("affected", count));
    }

    public record Filter(@Size(max = 20) String guestName, @Size(max = 20) String phone,
        @Size(max = 100) String productName, @Min(0) @Max(2) Integer status,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate)
    {
    }

    public record Handling(@Min(1) @Max(2) Integer status, @Size(max = 200) String handleRemark, @NotNull @Min(1) Long version)
    {
    }

    public record Item(@NotBlank String id, @NotNull @Min(1) Long version)
    {
    }

    public record BatchHandling(@NotEmpty List<@NotNull @Valid Item> items, @NotNull @Min(1) @Max(2) Integer status,
        @Size(max = 200) String handleRemark)
    {
    }

    public record BatchDelete(@NotEmpty List<String> ids)
    {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Summary(String id, String guestName, String maskedPhone, String company, String productId,
        String productName, String contentSummary, int status, OffsetDateTime createTime, long version)
    {
        static Summary from(VisitorMessage row)
        {
            return new Summary(Long.toString(row.id()), row.guestName(), row.maskedPhone(), row.company(),
                stringId(row.productId()), row.productName(), summary(row.content()), row.status(), timestamp(row.createTime()),
                row.version());
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Detail(String id, String guestName, String maskedPhone, String company, String productId, String productName,
        String contentSummary, int status, OffsetDateTime createTime, long version, String phone, String content,
        String sourceType, String submitIp, String deptId, String handleRemark, String handleBy, String handleByName,
        OffsetDateTime handleTime, String privacyVersion)
    {
        static Detail from(VisitorMessage row, String phone, boolean contact)
        {
            return new Detail(Long.toString(row.id()), row.guestName(), row.maskedPhone(), row.company(),
                stringId(row.productId()), row.productName(), summary(row.content()), row.status(), timestamp(row.createTime()),
                row.version(), phone, row.content(), row.sourceType(), contact ? row.submitIp() : null,
                Long.toString(row.deptId()), row.handleRemark(), stringId(row.handleBy()), row.handleByName(),
                timestamp(row.handleTime()), row.privacyVersion());
        }
    }
}
