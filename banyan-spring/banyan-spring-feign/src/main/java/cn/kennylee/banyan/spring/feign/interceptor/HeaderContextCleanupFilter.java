package cn.kennylee.banyan.spring.feign.interceptor;

import cn.kennylee.banyan.commons.http.HeaderContextHolder;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 请求结束清理出站 header 上下文，避免线程复用导致跨请求 header 泄漏。
 *
 * @author kennylee
 * @since 0.1.0
 */
public class HeaderContextCleanupFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            filterChain.doFilter(request, response);
        } finally {
            HeaderContextHolder.clear();
        }
    }
}
