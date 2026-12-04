package com.instrument.portal.service;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import com.instrument.common.exception.ApiException;
import com.instrument.portal.domain.MessageQuery;
import com.instrument.portal.domain.Product;
import com.instrument.portal.mapper.VisitorMessageMapper;
import com.instrument.portal.service.ProductService.ProductDetails;
import com.instrument.portal.service.VisitorMessageService.VersionedId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class VisitorMessageServiceTest
{
    private final VisitorMessageMapper mapper = mock(VisitorMessageMapper.class);
    private final MessageGate gate = mock(MessageGate.class);
    private final MessagePrivacy privacy = mock(MessagePrivacy.class);
    private final ProductService products = mock(ProductService.class);
    private final VisitorMessageService service = new VisitorMessageService(mapper, products, privacy, gate, 103, "v1", "");

    @Test
    @DisplayName("VIS-03 越界 ID 造成整批操作失败")
    void mixedScopeBatchCannotWriteAnyRows()
    {
        MessageQuery scope = MessageQuery.scope();
        when(mapper.lockVersion(scope, 17)).thenReturn(1L);
        when(mapper.lockVersion(scope, 18)).thenReturn(null);

        ApiException error = assertThrows(ApiException.class, () -> service.handle(scope,
            List.of(new VersionedId(17, 1), new VersionedId(18, 1)), 1, null, 2, "operator"));

        assertThat(error.getStatus()).isEqualTo(404);
        verify(mapper, never()).handle(anyLong(), anyLong(), any(), any(), anyLong(), anyString());
    }

    @Test
    @DisplayName("VIS-04 返回当前版本以处理并发冲突")
    void staleVersionDoesNotChangeMessage()
    {
        MessageQuery scope = MessageQuery.scope();
        when(mapper.lockVersion(scope, 17)).thenReturn(3L);

        ApiException error = assertThrows(ApiException.class, () -> service.handle(scope,
            List.of(new VersionedId(17, 2)), 1, null, 2, "operator"));

        assertThat(error.response().data()).containsEntry("reason", "STALE_VERSION").containsEntry("currentVersion", 3L);
        verify(mapper, never()).handle(anyLong(), anyLong(), any(), any(), anyLong(), anyString());
    }

    @Test
    @DisplayName("MSG-05 隐私版本过期时不消费挑战或读取私有存储")
    void staleConsentDoesNotReserveQuota()
    {
        var submission = new VisitorMessageService.Submission("测试访客", "021-55550123", null, null, null,
            "请提供压力变送器的规格以及测试报价。", "challenge", "TEST", "outdated");

        ApiException error = assertThrows(ApiException.class, () -> service.submit(submission, "127.0.0.1"));

        assertThat(error.response().data()).containsEntry("reason", "PRIVACY_VERSION_CHANGED");
        verifyNoInteractions(mapper, gate, privacy);
    }

    @Test
    @DisplayName("审核词与留言使用相同的全半角、大小写和空白规范")
    void blockedWordsUseTheSameNormalizationAsMessageContent()
    {
        var moderated = new VisitorMessageService(mapper, products, privacy, gate, 103, "v1", " ＡＢＣ　 ＤＥＦ ");
        var submission = new VisitorMessageService.Submission("测试访客", "021-55550123", null, null, null,
            "测试留言包含 abc def 字样", "challenge", "TEST", "v1");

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
        when(mapper.validDepartment(103)).thenReturn(true);
        var submission = new VisitorMessageService.Submission("测试访客", "021-55550123", null, 7L, input,
            "请提供压力变送器的规格以及测试报价。", "challenge", "TEST", "v1");

        TransactionSynchronizationManager.initSynchronization();
        try
        {
            service.submit(submission, "127.0.0.1");
            verify(mapper).insert(argThat(row -> Long.valueOf(7).equals(row.productId())
                && "PRODUCT_DETAIL".equals(row.sourceType()) && java.util.Objects.equals(expected, row.productName())));
        }
        finally
        {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}
