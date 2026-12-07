package cn.kennylee.banyan.remote.feign.client;

import cn.kennylee.banyan.remote.RemoteClientConfig;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteFeignAutoConfiguration;
import cn.kennylee.banyan.remote.feign.fixture.timeout.DefaultTimeoutApi;
import cn.kennylee.banyan.remote.feign.fixture.timeout.LongTimeoutApi;
import cn.kennylee.banyan.remote.feign.fixture.timeout.ShortTimeoutApi;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 超时在真实调用中生效的测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RemoteTimeoutIntegrationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RemoteFeignAutoConfiguration.class,
                    FeignAutoConfiguration.class, HttpMessageConvertersAutoConfiguration.class));

    private HttpServer server;

    private int port;

    /**
     * 启动一个延迟 300 毫秒返回的服务端。
     *
     * @throws IOException 启动失败
     */
    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/slow", exchange -> {
            try {
                Thread.sleep(300);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            byte[] body = "ok".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        port = server.getAddress().getPort();
    }

    /**
     * 关闭服务端。
     */
    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    /**
     * 读取超时短的接口失败，读取超时长的接口成功，两者互不影响。
     */
    @Test
    void appliesEachClientReadTimeout() {
        // when / then
        runner.withPropertyValues(basePackages(), url()).run(context -> {
            assertThat(context).hasNotFailed();
            assertEquals("ok", context.getBean(LongTimeoutApi.class).call());
            assertThrows(Exception.class, () -> context.getBean(ShortTimeoutApi.class).call());
        });
    }

    /**
     * 注解未填写时使用全局配置的超时。
     */
    @Test
    void appliesGlobalTimeout() {
        // when / then
        runner.withPropertyValues(basePackages(), url(),
                RemoteClientConfig.PREFIX + ".read-timeout=100").run(context -> {
            assertThat(context).hasNotFailed();
            assertThrows(Exception.class, () -> context.getBean(DefaultTimeoutApi.class).call());
        });
    }

    private String basePackages() {
        return RemoteClientConfig.PREFIX + ".client.base-packages="
                + ShortTimeoutApi.class.getPackageName() + "," + LongTimeoutApi.class.getPackageName();
    }

    private String url() {
        return "test.remote.url=http://localhost:" + port;
    }
}
