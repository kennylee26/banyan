package cn.kennylee.banyan.test.contract;

import cn.kennylee.banyan.thirdparty.transport.ExchangeTransport;
import cn.kennylee.banyan.thirdparty.transport.JdkHttpClientTransport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;

import java.io.IOException;

/**
 * 让核心模块的默认 JDK 传输跑同一套传输契约用例。
 *
 * @author kennylee
 * @since 0.1.0
 */
class JdkTransportContractTest extends ExchangeTransportContract {

    /** 本地 HTTP 服务。 */
    private static ContractHttpServer server;

    /** 被测传输。 */
    private static final JdkHttpClientTransport TRANSPORT = new JdkHttpClientTransport();

    /**
     * 启动本地服务。
     *
     * @throws IOException 启动失败
     */
    @BeforeAll
    static void startServer() throws IOException {
        server = new ContractHttpServer();
    }

    /** 关闭本地服务。 */
    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.close();
        }
    }

    @Override
    protected ExchangeTransport transport() {
        return TRANSPORT;
    }

    @Override
    protected String reachableUrl(String path) {
        return server.url(path);
    }
}
