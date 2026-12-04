package com.instrument.web.controller.api;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import com.instrument.common.core.domain.entity.SysUser;
import com.instrument.common.exception.ApiException;
import com.instrument.system.service.ISysUserService;
import com.instrument.system.service.impl.AdminUserService;
import com.instrument.web.controller.api.AdminUserController.UserUpdate;

@Component
public class AdminUserSpreadsheet
{
    private static final Logger log = LoggerFactory.getLogger(AdminUserSpreadsheet.class);
    private static final int MAX_BYTES = 10 * 1024 * 1024;
    private static final List<String> HEADERS = List.of("账号", "姓名", "部门 ID", "角色 ID（逗号分隔）",
        "手机号", "邮箱", "性别（0/1/2）", "状态（0/1）", "备注");

    private final AdminUserService management;
    private final ISysUserService users;
    private final Validator validator;

    public AdminUserSpreadsheet(AdminUserService management, ISysUserService users, Validator validator)
    {
        this.management = management;
        this.users = users;
        this.validator = validator;
    }

    public void template(HttpServletResponse response) throws IOException
    {
        try (XSSFWorkbook workbook = new XSSFWorkbook())
        {
            Sheet sheet = workbook.createSheet("用户");
            Row header = sheet.createRow(0);
            var textStyle = workbook.createCellStyle();
            textStyle.setDataFormat(workbook.createDataFormat().getFormat("@"));
            for (int column = 0; column < HEADERS.size(); column++)
            {
                header.createCell(column).setCellValue(HEADERS.get(column));
                sheet.setDefaultColumnStyle(column, textStyle);
                sheet.setColumnWidth(column, 22 * 256);
            }
            AdminUserController.attachment(response, "user-import.xlsx");
            workbook.write(response.getOutputStream());
        }
    }

    public ImportResult importFile(MultipartFile file, boolean updateSupport) throws IOException
    {
        if (file.isEmpty())
        {
            throw new ApiException(400, "BAD_REQUEST", "请选择上传文件");
        }
        if (file.getSize() > MAX_BYTES)
        {
            throw new ApiException(413, "FILE_TOO_LARGE", "导入文件不能超过 10 MiB");
        }
        try (BufferedInputStream stream = new BufferedInputStream(file.getInputStream()))
        {
            stream.mark(4);
            byte[] signature = stream.readNBytes(4);
            stream.reset();
            if (!Arrays.equals(signature, new byte[] { 80, 75, 3, 4 }))
            {
                throw new ApiException(415, "UNSUPPORTED_MEDIA", "请选择 XLSX 文件");
            }
            try (XSSFWorkbook workbook = new XSSFWorkbook(stream))
            {
                if (workbook.getNumberOfSheets() == 0)
                {
                    throw invalidTemplate();
                }
                return importSheet(workbook.getSheetAt(0), updateSupport);
            }
            catch (IOException | IllegalArgumentException error)
            {
                throw invalidTemplate();
            }
        }
    }

    private ImportResult importSheet(Sheet sheet, boolean updateSupport)
    {
        DataFormatter formatter = new DataFormatter();
        if (sheet.getRow(0) == null || !readRow(formatter, sheet.getRow(0)).equals(HEADERS))
        {
            throw invalidTemplate();
        }
        int inserted = 0;
        int updated = 0;
        List<RowError> errors = new ArrayList<>();
        for (Row row : sheet)
        {
            if (row.getRowNum() == 0)
            {
                continue;
            }
            List<String> cells = readRow(formatter, row);
            if (cells.stream().allMatch(String::isEmpty))
            {
                continue;
            }
            try
            {
                if (saveRow(cells, updateSupport))
                {
                    inserted++;
                }
                else
                {
                    updated++;
                }
            }
            catch (ApiException error)
            {
                errors.add(new RowError(row.getRowNum() + 1, error.getMessage()));
            }
            catch (RuntimeException error)
            {
                log.warn("用户导入第 {} 行写入失败，异常类型 {}", row.getRowNum() + 1, error.getClass().getSimpleName());
                errors.add(new RowError(row.getRowNum() + 1, "保存失败，请重试"));
            }
        }
        return new ImportResult(inserted, updated, errors.size(), List.copyOf(errors));
    }

    private boolean saveRow(List<String> cells, boolean updateSupport)
    {
        String userName = cells.get(0);
        SysUser existing = users.selectUserByUserName(userName);
        if (existing != null && !updateSupport)
        {
            throw new ApiException(409, "CONFLICT", "账号已存在");
        }
        List<String> roleIds = Arrays.stream(cells.get(3).split("[,，]", -1)).map(String::trim).toList();
        UserUpdate request = new UserUpdate(existing == null ? "1" : existing.getUserId().toString(),
            cells.get(1), cells.get(2), cells.get(4), cells.get(5), optionalNumber(cells.get(6)),
            optionalNumber(cells.get(7)), roleIds, null, cells.get(8));
        String fieldError = validator.validate(request).stream()
            .map(ConstraintViolation::getPropertyPath).map(Object::toString).sorted().findFirst().orElse(null);
        if (fieldError != null)
        {
            throw new ApiException(400, "BAD_REQUEST", "字段无效 " + fieldError);
        }
        SysUser user = AdminUserController.profile(request);
        user.setUserName(userName);
        if (existing == null)
        {
            management.importNew(user);
            return true;
        }
        user.setUserId(existing.getUserId());
        management.update(user);
        return false;
    }

    private List<String> readRow(DataFormatter formatter, Row row)
    {
        List<String> values = new ArrayList<>();
        for (int column = 0; column < HEADERS.size(); column++)
        {
            values.add(formatter.formatCellValue(row.getCell(column)).trim());
        }
        return values;
    }

    private Integer optionalNumber(String value)
    {
        if (value.isEmpty())
        {
            return null;
        }
        try
        {
            return Integer.parseInt(value);
        }
        catch (NumberFormatException error)
        {
            throw new ApiException(400, "BAD_REQUEST", "性别或状态必须填数字");
        }
    }

    private ApiException invalidTemplate()
    {
        return new ApiException(400, "BAD_REQUEST", "无法读取 XLSX，请使用用户导入模板");
    }

    public record ImportResult(int inserted, int updated, int failed, List<RowError> errors)
    {
    }

    public record RowError(int row, String message)
    {
    }
}
