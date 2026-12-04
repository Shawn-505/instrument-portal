package com.instrument.web.controller.api;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.instrument.common.core.domain.ApiResponse;
import com.instrument.common.exception.ApiException;
import com.instrument.system.service.ISysDictTypeService;

@RestController
@RequestMapping("/api/admin/system")
public class AdminLookupController
{
    private final ISysDictTypeService dictionaries;

    public AdminLookupController(ISysDictTypeService dictionaries)
    {
        this.dictionaries = dictionaries;
    }

    @GetMapping("/dict/data/type/{dictType}")
    public ApiResponse<List<DictEntry>> dictionary(@PathVariable String dictType)
    {
        if (!dictType.matches("[A-Za-z0-9_]{1,100}"))
        {
            throw new ApiException(400, "BAD_REQUEST", "字典类型无效");
        }
        var entries = dictionaries.selectDictDataByType(dictType);
        return ApiResponse.ok(entries == null ? List.of() : entries.stream()
            .map(entry -> new DictEntry(entry.getDictLabel(), entry.getDictValue(), entry.getDictSort(),
                entry.getListClass())).toList());
    }

    public record DictEntry(String dictLabel, String dictValue, Long dictSort, String listClass)
    {
    }
}
