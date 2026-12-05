package com.instrument.portal.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.instrument.common.exception.ApiException;
import com.instrument.portal.domain.Category;
import com.instrument.portal.domain.PortalAsset;
import com.instrument.portal.domain.PortalAsset.Purpose;
import com.instrument.portal.domain.Product;
import com.instrument.portal.domain.ProductFields;
import com.instrument.portal.domain.ProductImage;
import com.instrument.portal.mapper.AssetMapper;
import com.instrument.portal.mapper.CatalogRevisionMapper;
import com.instrument.portal.mapper.CategoryMapper;
import com.instrument.portal.mapper.ProductMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest
{
    @Mock
    private ProductMapper products;
    @Mock
    private CategoryMapper categories;
    @Mock
    private AssetMapper assets;
    @Mock
    private PortalAssetService imageStorage;
    @Mock
    private CatalogRevisionMapper revision;
    @InjectMocks
    private ProductService service;

    @Test
    @DisplayName("PROD-03 旧版本编辑不触碰图片或目录版本")
    void staleEditLeavesExistingState()
    {
        when(products.find(11L)).thenReturn(product(11, 0, 3));
        ProductFields fields = new ProductFields(21, "测试仪表", "说明", 25, List.of(26L), 0, null, false);

        ApiException error = assertThrows(ApiException.class, () -> service.update(11, 2, fields, "operator"));

        assertThat(error.response().data()).containsEntry("reason", "STALE_VERSION").containsEntry("currentVersion", 3L);
        verify(products, never()).clearImages(anyLong(), anyString());
        verify(revision, never()).increment(anyString());
    }

    @Test
    @DisplayName("PROD-04 草稿不能直接下架")
    void draftCannotBeUnpublished()
    {
        when(products.find(11L)).thenReturn(product(11, 0, 1));

        ApiException error = assertThrows(ApiException.class, () -> service.changeStatus(11, 1, 2, 1, "operator"));

        assertThat(error.response().data()).containsEntry("reason", "INVALID_PRODUCT_STATUS");
        verify(products, never()).status(anyLong(), anyLong(), anyInt(), anyString());
    }

    @Test
    @DisplayName("PROD-04 上架成功写入状态流水并更新目录版本")
    void publishRecordsTransitionAndUpdatesCatalog()
    {
        when(products.find(11L)).thenReturn(product(11, 0, 1));
        when(categories.list()).thenReturn(List.of(new Category(21, 0, "压力仪表", "C", 0, null, null, 0,
            null, null, null)));
        when(assets.find(25L)).thenReturn(new PortalAsset(25, "asset", Purpose.PRODUCT_MAIN, "image/png", 16, 1));
        when(products.status(11, 1, 1, "operator")).thenReturn(1);

        assertThat(service.changeStatus(11, 1, 1, 1, "operator")).isEqualTo(1);

        verify(products).recordStatus(11, 0, 1, 1, "operator");
        verify(revision).increment("operator");
    }

    @Test
    @DisplayName("PROD-05 批次含已上架产品时拒绝删除所有选中项")
    void batchDeleteValidatesAllRowsBeforeWriting()
    {
        when(products.find(11L)).thenReturn(product(11, 0, 1));
        when(products.find(12L)).thenReturn(product(12, 1, 1));

        ApiException error = assertThrows(ApiException.class, () -> service.delete(List.of(11L, 12L), "operator"));

        assertThat(error.response().data()).containsEntry("reason", "INVALID_PRODUCT_STATUS");
        verify(products, never()).delete(anyLong(), anyString());
        verify(products, never()).clearImages(anyLong(), anyString());
        verifyNoInteractions(imageStorage);
    }

    @Test
    void batchDeleteChecksDistinctImageCandidatesAfterRemovingAllSelectedProducts()
    {
        List<Long> productIds = List.of(11L, 12L);
        when(products.find(11L)).thenReturn(product(11, 0, 1));
        when(products.find(12L)).thenReturn(product(12, 2, 1));
        when(products.images(productIds)).thenReturn(List.of(new ProductImage(11, 26), new ProductImage(12, 26),
            new ProductImage(12, 27)));

        assertThat(service.delete(productIds, "operator")).isEqualTo(2);

        var order = inOrder(products, imageStorage);
        order.verify(products).images(productIds);
        order.verify(products).clearImages(11, "operator");
        order.verify(products).delete(11, "operator");
        order.verify(products).clearImages(12, "operator");
        order.verify(products).delete(12, "operator");
        order.verify(imageStorage).queueUnreferencedProductImages(Set.of(25L, 26L, 27L), "operator");
    }

    @Test
    @DisplayName("PUB-04 下架产品公开详情使用专用原因")
    void unpublishedDetailReturnsExplicitReason()
    {
        when(products.find(11L)).thenReturn(product(11, 2, 3));

        ApiException error = assertThrows(ApiException.class, () -> service.publicDetail(11));

        assertThat(error.getStatus()).isEqualTo(404);
        assertThat(error.response().data()).containsEntry("reason", "PRODUCT_UNPUBLISHED");
    }

    private Product product(long id, int status, long version)
    {
        return new Product(id, 21L, "测试仪表", "说明", 25L, 0, status, null, null, null, version,
            LocalDateTime.of(2026, 12, 1, 0, 0), null);
    }
}
