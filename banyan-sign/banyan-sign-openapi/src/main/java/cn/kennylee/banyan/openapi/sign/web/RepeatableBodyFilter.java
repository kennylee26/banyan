package cn.kennylee.banyan.openapi.sign.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Locale;

/**
 * 把请求包装为可重复读：下游验签、解密与业务代码可以多次读取 body。
 *
 * <p>已经缓存过（属性存在）的请求不再重复包装。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@Slf4j
public class RepeatableBodyFilter extends OncePerRequestFilter {

    /** multipart 前缀：文件上传不缓存，避免把大文件读进内存。 */
    private static final String MULTIPART_PREFIX = "multipart/";

    /** 表单类型：参数走 Servlet 的 getParameterMap，包装 body 会让参数解析读空。 */
    private static final String FORM_TYPE = "application/x-www-form-urlencoded";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (request.getAttribute(CachedBodyRequestWrapper.CACHED_BODY_ATTRIBUTE) != null
                || isMultipart(request) || isForm(request)) {
            filterChain.doFilter(request, response);
            return;
        }
        log.trace("包装请求体以支持重复读取: method={}, path={}",
                request.getMethod(), request.getRequestURI());
        try {
            filterChain.doFilter(new CachedBodyRequestWrapper(request), response);
        } catch (BodyTooLargeException e) {
            response.sendError(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, e.getMessage());
        }
    }

    /** 是否为文件上传请求。 */
    private static boolean isMultipart(HttpServletRequest request) {
        String contentType = request.getContentType();
        return contentType != null
                && contentType.toLowerCase(Locale.ROOT).startsWith(MULTIPART_PREFIX);
    }

    /** 是否为表单请求。 */
    private static boolean isForm(HttpServletRequest request) {
        String contentType = request.getContentType();
        return contentType != null
                && contentType.toLowerCase(Locale.ROOT).startsWith(FORM_TYPE);
    }
}
