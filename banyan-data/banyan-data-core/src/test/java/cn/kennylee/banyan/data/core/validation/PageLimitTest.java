package cn.kennylee.banyan.data.core.validation;

import cn.kennylee.banyan.commons.error.BanyanException;
import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.data.core.page.PageDto;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 分页入口最大页码校验测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class PageLimitTest {

    /** 子类 DTO 继承注解后同样生效。 */
    @Test
    void rejectsPageBeyondMaxOnSubclass() {
        // given
        PageDto page = new PageDto();
        page.setPageNo(10001);
        page.setPageSize(10);

        // when
        BanyanException exception = assertThrows(BanyanException.class, () -> PageLimit.validate(page));

        // then
        assertEquals(ErrorCode.MAX_PAGE_EXCEEDED, exception.getErrorCode());
    }

    /** 正常页码放行。 */
    @Test
    void acceptsNormalPage() {
        // given
        PageDto page = new PageDto();
        page.setPageNo(1);
        page.setPageSize(10);

        // when
        assertDoesNotThrow(() -> PageLimit.validate(page));
    }

    /** 每页条数小于 1 拒绝。 */
    @Test
    void rejectsNonPositivePageSize() {
        // given
        PageDto page = new PageDto();
        page.setPageNo(1);
        page.setPageSize(0);

        // when
        BanyanException exception = assertThrows(BanyanException.class, () -> PageLimit.validate(page));

        // then
        assertEquals(ErrorCode.INVALID_PAGINATION, exception.getErrorCode());
    }

    /** 页码小于 1 拒绝。 */
    @Test
    void rejectsNonPositivePageNo() {
        // given
        PageDto page = new PageDto();
        page.setPageNo(0);
        page.setPageSize(10);

        // when
        BanyanException exception = assertThrows(BanyanException.class, () -> PageLimit.validate(page));

        // then
        assertEquals(ErrorCode.INVALID_PAGINATION, exception.getErrorCode());
    }

    /** pageSize 等于默认总记录数上限时，第一页放行。 */
    @Test
    void acceptsPageSizeEqualToDefaultTotalRecords() {
        // given
        PageDto page = new PageDto();
        page.setPageNo(1);
        page.setPageSize(100_000);

        // when
        assertDoesNotThrow(() -> PageLimit.validate(page));
    }

    /** pageSize 超过默认总记录数上限时拒绝。 */
    @Test
    void rejectsPageSizeAboveDefaultTotalRecords() {
        // given
        PageDto page = new PageDto();
        page.setPageNo(1);
        page.setPageSize(100_001);

        // when
        BanyanException exception = assertThrows(BanyanException.class, () -> PageLimit.validate(page));

        // then
        assertEquals(ErrorCode.MAX_PAGE_EXCEEDED, exception.getErrorCode());
    }

    /** 固定 pageSize 时，最大页码放行。 */
    @Test
    void acceptsMaxPageNoForFixedPageSize() {
        // given
        PageDto page = new PageDto();
        page.setPageSize(10);
        page.setPageNo(10_000);

        // when
        assertDoesNotThrow(() -> PageLimit.validate(page));
    }

    /** 固定 pageSize 时，超过最大页码拒绝。 */
    @Test
    void rejectsPageNoBeyondBoundaryForFixedPageSize() {
        // given
        PageDto page = new PageDto();
        page.setPageSize(10);
        page.setPageNo(10_001);

        // when
        BanyanException exception = assertThrows(BanyanException.class, () -> PageLimit.validate(page));

        // then
        assertEquals(ErrorCode.MAX_PAGE_EXCEEDED, exception.getErrorCode());
    }

    /** 自定义总记录数上限：边界内放行。 */
    @Test
    void acceptsWithinCustomTotalRecords() {
        // given
        SmallPage page = new SmallPage(2, 50);

        // when
        assertDoesNotThrow(() -> PageLimit.validate(page));
    }

    /** 自定义总记录数上限：pageSize 超过上限拒绝。 */
    @Test
    void rejectsPageSizeAboveCustomTotalRecords() {
        // given
        SmallPage page = new SmallPage(1, 101);

        // when
        BanyanException exception = assertThrows(BanyanException.class, () -> PageLimit.validate(page));

        // then
        assertEquals(ErrorCode.MAX_PAGE_EXCEEDED, exception.getErrorCode());
    }

    /** 自定义总记录数上限 100 的分页入参。 */
    @DynamicMaxPage(totalRecords = 100)
    static class SmallPage {

        private final int pageNo;

        private final int pageSize;

        SmallPage(int pageNo, int pageSize) {
            this.pageNo = pageNo;
            this.pageSize = pageSize;
        }

        public int getPageNo() {
            return pageNo;
        }

        public int getPageSize() {
            return pageSize;
        }
    }
}
