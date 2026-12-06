package com.instrument.portal.service;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import com.instrument.common.exception.ApiException;
import com.instrument.portal.domain.Product;
import com.instrument.portal.mapper.VisitorMessageMapper;
import com.instrument.portal.service.ProductService.ProductDetails;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class VisitorMessageServiceTest
{
    private final VisitorMessageMapper mapper = mock(VisitorMessageMapper.class);
    private final MessageGate gate = mock(MessageGate.class);
    private final MessagePrivacy privacy = mock(MessagePrivacy.class);
    private final ProductService products = mock(ProductService.class);
    private final VisitorMessageService service = new VisitorMessageService(mapper, products, privacy, gate, "");

    @Test
    @DisplayName("VIS-03 不存在的留言 ID 造成整批操作失败")
    void batchWithMissingMessageCannotWriteAnyRows()
    {
        when(mapper.lockMessage(17)).thenReturn(17L);
        when(mapper.lockMessage(18)).thenReturn(null);

        ApiException error = assertThrows(ApiException.class, () -> service.handle(
            List.of(17L, 18L), 1, null, "operator"));

        assertThat(error.getStatus()).isEqualTo(404);
        verify(mapper, never()).handle(anyLong(), any(), any(), anyString());
    }

    @Test
    @DisplayName("VIS-04 批量处理先按 ID 顺序锁定留言再更新")
    void batchHandlingLocksAllMessagesBeforeUpdating()
    {
        when(mapper.lockMessage(17)).thenReturn(17L);
        when(mapper.lockMessage(18)).thenReturn(18L);

        assertThat(service.handle(List.of(18L, 17L), 1, null, "operator")).isEqualTo(2);

        var calls = inOrder(mapper);
        calls.verify(mapper).lockMessage(17);
        calls.verify(mapper).lockMessage(18);
        calls.verify(mapper).handle(17, 1, null, "operator");
        calls.verify(mapper).handle(18, 1, null, "operator");
    }

    @Test
    @DisplayName("审核词与留言使用相同的全半角、大小写和空白规范")
    void blockedWordsUseTheSameNormalizationAsMessageContent()
    {
        var moderated = new VisitorMessageService(mapper, products, privacy, gate, " ＡＢＣ　 ＤＥＦ ");
        var submission = new VisitorMessageService.Submission("测试访客", "021-55550123", null, null, null,
            "测试留言包含 abc def 字样", "challenge", "TEST");

        ApiException error = assertThrows(ApiException.class, () -> moderated.submit(submission, "127.0.0.1"));

        assertThat(error.response().data()).containsEntry("reason", "CONTENT_REJECTED");
        verifyNoInteractions(mapper, gate, privacy);
    }

    @ParameterizedTest
    @CsvSource({ "访客修改的名称, 访客修改的名称", ", 目录名称", "'', " })
    @DisplayName("MSG-02 保留访客提交的产品名，兼容省略名称并允许清空")
    void submittedProductNameTakesPrecedenceOverCatalogName(String input, String expected)
    {
        var product = new Product(7, 2, "目录名称", null, 1, 0, 1, null, null, null, 1, null, null);
        when(products.publicDetail(7)).thenReturn(new ProductDetails(product, List.of(), List.of(), List.of()));
        var submission = new VisitorMessageService.Submission("测试访客", "021-55550123", null, 7L, input,
            "请提供压力变送器的规格以及测试报价。", "challenge", "TEST");

        TransactionSynchronizationManager.initSynchronization();
        try
        {
            service.submit(submission, "127.0.0.1");
            verify(mapper).insert(argThat(row -> Long.valueOf(7).equals(row.productId())
                && "/products/7".equals(row.sourcePage()) && java.util.Objects.equals(expected, row.productName())));
        }
        finally
        {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}
