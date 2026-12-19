package cn.kennylee.banyan.spring.gateway.filter;

import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayAutoConfiguration;
import cn.kennylee.banyan.spring.gateway.autoconfigure.GatewayMissingClassAutoConfiguration;
import cn.kennylee.banyan.spring.gateway.support.GatewayFilterTestSupport;
import cn.kennylee.banyan.spring.gateway.support.LogCapture;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * classpath 缺少 trace 模块时的 traceId 行为测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class TraceIdAbsentTest {

    /** 缺 trace 模块时日志照常输出且不含 traceId 字段，无 WARN，应用正常启动。 */
    @Test
    void omitsTraceIdFieldWithoutTraceModule() {
        // given
        LogCapture logs = LogCapture.attach("cn.kennylee.banyan.spring.gateway");
        try {
            // when
            new ApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(
                            GatewayAutoConfiguration.class, GatewayMissingClassAutoConfiguration.class))
                    .withClassLoader(new FilteredClassLoader(
                            "cn.kennylee.banyan.trace.support.TraceExchange"))
                    .run(context -> {
                        // then
                        assertThat(context).hasNotFailed();
                        assertThat(context).hasSingleBean(GatewayRequestLogFilter.class);
                        GatewayRequestLogFilter filter = context.getBean(GatewayRequestLogFilter.class);
                        MockServerWebExchange exchange = GatewayFilterTestSupport.exchangeOf(
                                MockServerHttpRequest.get("/api/demo").build());
                        filter.filter(exchange, GatewayFilterTestSupport.jsonChain("{}")).block();

                        List<String> debug = logs.debugMessages();
                        assertThat(debug).filteredOn(m -> m.startsWith("网关请求")).hasSize(1);
                        assertThat(debug).filteredOn(m -> m.startsWith("网关响应")).hasSize(1);
                        assertThat(debug).noneMatch(m -> m.contains("traceId"));
                        assertThat(logs.warnMessages()).isEmpty();
                    });
        } finally {
            logs.close();
        }
    }
}
