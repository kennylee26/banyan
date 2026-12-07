package cn.kennylee.banyan.remote.feign.client;

import cn.kennylee.banyan.remote.RemoteClientConfig;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteConnectionPoolRegistry;
import cn.kennylee.banyan.remote.feign.autoconfigure.RemoteFeignAutoConfiguration;
import cn.kennylee.banyan.remote.feign.fixture.pool.HttpPoolApi;
import cn.kennylee.banyan.remote.feign.fixture.pool.NoPoolApi;
import cn.kennylee.banyan.remote.feign.fixture.pool.OkHttpPoolApi;
import cn.kennylee.banyan.remote.feign.fixture.pool.SharedOneApi;
import cn.kennylee.banyan.remote.feign.fixture.pool.SharedTwoApi;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 连接池在真实调用中的行为测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RemoteConnectionPoolIntegrationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RemoteFeignAutoConfiguration.class,
                    FeignAutoConfiguration.class, HttpMessageConvertersAutoConfiguration.class));

    private HttpServer server;

    private int port;

    /**
     * 启动返回来源端口的服务端。
     *
     * @throws IOException 启动失败
     */
    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/port", exchange -> {
            byte[] body = String.valueOf(exchange.getRemoteAddress().getPort())
                    .getBytes(StandardCharsets.UTF_8);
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
     * HttpClient 5 的池连续两次调用复用同一条连接。
     */
    @Test
    void reusesConnectionWithHttpClient5() {
        // when / then
        runner.withPropertyValues(properties(RemoteClientConfig.PREFIX + ".pools.http-pool.type=http-client5")).run(context -> {
            assertThat(context).hasNotFailed();
            HttpPoolApi api = context.getBean(HttpPoolApi.class);
            assertEquals(api.port(), api.port());
        });
    }

    /**
     * OkHttp 的池连续两次调用复用同一条连接。
     */
    @Test
    void reusesConnectionWithOkHttp() {
        // when / then
        runner.withPropertyValues(properties(RemoteClientConfig.PREFIX + ".pools.okhttp-pool.type=okhttp")).run(context -> {
            assertThat(context).hasNotFailed();
            OkHttpPoolApi api = context.getBean(OkHttpPoolApi.class);
            assertEquals(api.port(), api.port());
        });
    }

    /**
     * 不同名字的池各自使用各自的连接。
     */
    @Test
    void isolatesDifferentPools() {
        // when / then
        runner.withPropertyValues(properties(RemoteClientConfig.PREFIX + ".pools.http-pool.type=http-client5",
                RemoteClientConfig.PREFIX + ".pools.okhttp-pool.type=okhttp")).run(context -> {
            assertThat(context).hasNotFailed();
            String httpFirst = context.getBean(HttpPoolApi.class).port();
            String okHttpFirst = context.getBean(OkHttpPoolApi.class).port();
            assertEquals(httpFirst, context.getBean(HttpPoolApi.class).port());
            assertEquals(okHttpFirst, context.getBean(OkHttpPoolApi.class).port());
            assertNotEquals(httpFirst, okHttpFirst);
        });
    }

    /**
     * 同名池的接口共用同一个池，第二次调用复用第一次建立的连接。
     */
    @Test
    void sharesPoolBetweenClients() {
        // when / then
        runner.withPropertyValues(properties(RemoteClientConfig.PREFIX + ".pools.shared-pool.type=okhttp")).run(context -> {
            assertThat(context).hasNotFailed();
            String first = context.getBean(SharedOneApi.class).port();
            assertEquals(first, context.getBean(SharedTwoApi.class).port());
        });
    }

    /**
     * 全局开启连接池时，显式关闭的接口不记录连接池设置，调用照常成功。
     */
    @Test
    void disablesPoolForSingleClient() {
        // when / then
        runner.withPropertyValues(properties(RemoteClientConfig.PREFIX + ".connection-pool=okhttp",
                RemoteClientConfig.PREFIX + ".pools.okhttp-pool.type=okhttp")).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(NoPoolApi.class).port()).isNotBlank();
            RemoteConnectionPoolRegistry registry = context.getBean(RemoteConnectionPoolRegistry.class);
            assertNull(registry.get(NoPoolApi.class.getName().replace('.', '-')));
        });
    }

    /**
     * 记录在注册表中的连接池参数与配置一致。
     */
    @Test
    void recordsConfiguredPoolSettings() {
        // when / then
        runner.withPropertyValues(properties(RemoteClientConfig.PREFIX + ".pools.http-pool.type=http-client5",
                RemoteClientConfig.PREFIX + ".pools.http-pool.max-connections=7",
                RemoteClientConfig.PREFIX + ".pools.http-pool.time-to-live=300",
                RemoteClientConfig.PREFIX + ".pools.http-pool.time-to-live-unit=minutes")).run(context -> {
            assertThat(context).hasNotFailed();
            RemoteConnectionPoolRegistry registry = context.getBean(RemoteConnectionPoolRegistry.class);
            var settings = registry.get(HttpPoolApi.class.getName().replace('.', '-'));
            assertThat(settings).isNotNull();
            assertEquals(7, settings.maxConnections());
            assertEquals(300, settings.timeToLive());
        });
    }

    /**
     * 应用关闭时释放连接池：清空缓存后再次取用会创建新的池。
     */
    @Test
    void releasesPoolOnShutdown() {
        // when / then
        runner.withPropertyValues(properties()).run(context -> {
            assertThat(context).hasNotFailed();
            RemoteConnectionPoolRegistry registry = context.getBean(RemoteConnectionPoolRegistry.class);
            var settings = registry.get(HttpPoolApi.class.getName().replace('.', '-'));
            RemoteConnectionPoolClients clients = context.getBean(RemoteConnectionPoolClients.class);
            feign.Client first = clients.client(settings);
            clients.destroy();
            feign.Client second = clients.client(settings);
            assertNotSame(first, second);
        });
    }

    /**
     * 选择了未引入的实现时启动失败，错误信息包含坐标。
     */
    @Test
    void failsWhenSelectedImplementationMissing() {
        // when / then
        runner.withClassLoader(new FilteredClassLoader("okhttp3"))
                .withPropertyValues(properties(RemoteClientConfig.PREFIX + ".connection-pool=okhttp",
                        RemoteClientConfig.PREFIX + ".pools.okhttp-pool.type=okhttp")).run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining("com.squareup.okhttp3:okhttp");
                });
    }

    private String[] properties(String... extra) {
        String[] base = {
                RemoteClientConfig.PREFIX + ".client.base-packages=" + HttpPoolApi.class.getPackageName(),
                "test.remote.url=http://localhost:" + port,
                RemoteClientConfig.PREFIX + ".pools.http-pool.type=http-client5",
                RemoteClientConfig.PREFIX + ".pools.okhttp-pool.type=okhttp",
                RemoteClientConfig.PREFIX + ".pools.shared-pool.type=okhttp"
        };
        String[] all = new String[base.length + extra.length];
        System.arraycopy(base, 0, all, 0, base.length);
        System.arraycopy(extra, 0, all, base.length, extra.length);
        return all;
    }
}
