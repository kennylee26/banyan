package cn.kennylee.banyan.test.contract;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * 传输契约用例的配套本地 HTTP 服务：不依赖外部服务。
 *
 * <p>提供的端点：回显、500、二进制、慢响应、重定向。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class ContractHttpServer implements AutoCloseable {

    /** 底层服务。 */
    private final HttpServer server;

    /** 服务线程池，关闭时一并停掉。 */
    private final java.util.concurrent.ExecutorService executor;

    /**
     * 启动服务，端口随机。
     *
     * @throws IOException 启动失败
     */
    public ContractHttpServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        this.executor = Executors.newFixedThreadPool(4);
        server.setExecutor(executor);
        registerEcho();
        registerStatus500();
        registerBinary();
        registerSlow();
        registerRedirect();
        server.start();
    }

    /**
     * 获取服务的基础地址。
     *
     * @return 基础地址
     */
    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /**
     * 拼出完整地址。
     *
     * @param path 路径
     * @return 完整地址
     */
    public String url(String path) {
        return baseUrl() + path;
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }

    /** 回显请求：方法、路径、查询、请求头、请求体。 */
    private void registerEcho() {
        server.createContext("/echo", exchange -> {
            try {
                byte[] requestBody = exchange.getRequestBody().readAllBytes();
                StringBuilder builder = new StringBuilder("{");
                builder.append("\"method\":\"").append(exchange.getRequestMethod()).append('"');
                builder.append(",\"path\":\"").append(exchange.getRequestURI().getPath()).append('"');
                builder.append(",\"query\":\"").append(
                        exchange.getRequestURI().getQuery() == null
                                ? "" : exchange.getRequestURI().getQuery()).append('"');
                builder.append(",\"body\":\"").append(new String(requestBody, StandardCharsets.UTF_8))
                        .append('"');
                exchange.getRequestHeaders().forEach((name, values) -> builder.append(",\"h_")
                        .append(name.toLowerCase()).append("\":\"")
                        .append(values.isEmpty() ? "" : values.get(0)).append('"'));
                builder.append('}');
                respond(exchange, 200, Map.of("Content-Type", "application/json"),
                        builder.toString());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } finally {
                exchange.close();
            }
        });
    }

    /** 返回 500。 */
    private void registerStatus500() {
        server.createContext("/status500", exchange -> {
            try {
                respond(exchange, 500, Map.of("Content-Type", "application/json"),
                        "{\"error\":\"server\"}");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } finally {
                exchange.close();
            }
        });
    }

    /** 返回二进制。 */
    private void registerBinary() {
        server.createContext("/binary", exchange -> {
            try {
                byte[] bytes = new byte[]{1, 2, 3, 4};
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } finally {
                exchange.close();
            }
        });
    }

    /** 慢响应：延迟后返回。 */
    private void registerSlow() {
        server.createContext("/slow", exchange -> {
            try {
                Thread.sleep(500L);
                respond(exchange, 200, Map.of(), "{\"code\":\"0\"}");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } finally {
                exchange.close();
            }
        });
    }

    /** 重定向到 /echo。 */
    private void registerRedirect() {
        server.createContext("/redirect", exchange -> {
            try {
                exchange.getResponseHeaders().add("Location", "/echo");
                exchange.sendResponseHeaders(302, -1);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            } finally {
                exchange.close();
            }
        });
    }

    private static void respond(HttpExchange exchange, int status,
                                Map<String, String> headers, String body) throws IOException {
        headers.forEach((name, value) -> exchange.getResponseHeaders().add(name, value));
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        }
    }

    /** 契约用例用到的路径清单。 */
    public static List<String> paths() {
        return List.of("/echo", "/status500", "/binary", "/slow", "/redirect");
    }
}
