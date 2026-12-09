package cn.kennylee.banyan.openapi.sign.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 请求体缓存过滤器的边界：JSON 请求包装，表单请求不包装。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RepeatableBodyFilterTest {

    /** 过滤器。 */
    private final RepeatableBodyFilter filter = new RepeatableBodyFilter();

    /** JSON 请求被包装，body 可重复读。 */
    @Test
    void wrapsJsonRequest() throws Exception {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/openapi/orders");
        request.setContentType("application/json");
        request.setContent("{\"a\":1}".getBytes(StandardCharsets.UTF_8));
        MockFilterChain chain = new MockFilterChain();

        // when
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        // then
        assertThat(chain.getRequest()).isInstanceOf(CachedBodyRequestWrapper.class);
    }

    /** 表单请求不包装：参数要由 Servlet 的 getParameterMap 解析，包装会让参数读空。 */
    @Test
    void skipsFormRequest() throws Exception {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/form");
        request.setContentType("application/x-www-form-urlencoded;charset=UTF-8");
        request.setContent("a=1&b=2".getBytes(StandardCharsets.UTF_8));
        MockFilterChain chain = new MockFilterChain();

        // when
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        // then
        // Mock 容器不解析表单参数，这里只断言请求未被包装
        assertThat(chain.getRequest()).isSameAs(request);
    }
}
