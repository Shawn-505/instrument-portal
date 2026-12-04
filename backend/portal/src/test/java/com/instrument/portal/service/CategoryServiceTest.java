package com.instrument.portal.service;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.instrument.common.exception.ApiException;
import com.instrument.portal.domain.Category;
import com.instrument.portal.domain.CategoryFields;
import com.instrument.portal.mapper.CatalogRevisionMapper;
import com.instrument.portal.mapper.CategoryMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest
{
    @Mock
    private CategoryMapper categories;

    @Mock
    private CatalogRevisionMapper revision;

    @InjectMocks
    private CategoryService service;

    @Test
    @DisplayName("CAT-02 末级分类不能创建下级")
    void leafCannotBecomeAParent()
    {
        when(categories.list()).thenReturn(List.of(category(1, 0, "C", 0)));
        CategoryFields request = new CategoryFields("下级", "C", 0, null, null, null);

        ApiException error = assertThrows(ApiException.class, () -> service.create(1, request, "operator"));

        assertThat(error.response().data().get("reason")).isEqualTo("INVALID_TREE_MOVE");
        verify(categories, never()).insert(anyLong(), any(), anyInt(), anyString());
        verify(revision, never()).increment(anyString());
    }

    @Test
    @DisplayName("CAT-03 校验移动后整棵子树的深度")
    void subtreeCannotExceedMaximumDepth()
    {
        when(categories.list()).thenReturn(List.of(category(1, 0, "M", 0), category(2, 1, "C", 0),
            category(3, 0, "M", 0), category(4, 3, "M", 0)));

        ApiException error = assertThrows(ApiException.class, () -> service.move(1, 4, List.of(1L), "operator"));

        assertThat(error.response().data().get("reason")).isEqualTo("INVALID_TREE_MOVE");
        verify(categories, never()).position(anyLong(), anyLong(), anyInt(), anyString());
    }

    @Test
    @DisplayName("CAT-03 同级集合已变化时拒绝重排")
    void staleSiblingSetCannotChangeOrder()
    {
        when(categories.list()).thenReturn(List.of(category(1, 0, "M", 0),
            category(2, 1, "C", 0), category(3, 1, "C", 0)));

        ApiException error = assertThrows(ApiException.class, () -> service.move(2, 1, List.of(2L), "operator"));

        assertThat(error.response().data().get("reason")).isEqualTo("SIBLING_SET_CHANGED");
        verify(categories, never()).position(anyLong(), anyLong(), anyInt(), anyString());
        verify(revision, never()).increment(anyString());
    }

    @Test
    @DisplayName("CAT-05 分类包含产品时返回依赖数量")
    void categoryWithProductsCannotBeDeleted()
    {
        when(categories.list()).thenReturn(List.of(category(1, 0, "C", 0)));
        when(categories.countProducts(1)).thenReturn(3);

        ApiException error = assertThrows(ApiException.class, () -> service.delete(1, "operator"));

        assertThat(error.response().data()).containsEntry("reason", "CATEGORY_IN_USE")
            .containsEntry("productCount", 3).containsEntry("childCount", 0);
        verify(categories, never()).delete(anyLong(), anyString());
    }

    @Test
    @DisplayName("PUB-01 公开分类树隐藏停用祖先下的整条分支")
    void publicTreeDoesNotExposeDescendantsOfDisabledParents()
    {
        when(categories.list()).thenReturn(List.of(category(1, 0, "M", 1), category(2, 1, "C", 0),
            category(3, 0, "M", 0), category(4, 3, "C", 0)));

        List<CategoryService.Node> visible = service.publicTree();

        assertThat(visible).hasSize(1);
        assertThat(visible.get(0).value().id()).isEqualTo(3);
        assertThat(visible.get(0).children()).extracting(node -> node.value().id()).containsExactly(4L);
    }

    private Category category(long id, long parent, String type, int status)
    {
        return new Category(id, parent, "分类" + id, type, 0, null, null, status, null,
            LocalDateTime.of(2026, 12, 1, 0, 0), null);
    }
}
