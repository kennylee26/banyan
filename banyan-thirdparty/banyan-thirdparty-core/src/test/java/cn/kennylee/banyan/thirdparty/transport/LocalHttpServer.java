package cn.kennylee.banyan.thirdparty.transport;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * 测试用的本地 HTTP 服务：按路径返回预设响应，不依赖外网。
 *
 * <p>记录收到的请求，供测试断言。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
final class LocalHttpServer implements AutoCloseable {

    /** 底层服务。 */
    private final HttpServer server;

    /** 收到的请求记录。 */
    private final List<Recorded> received = new ArrayList<>();

    /**
     * 启动本地服务，端口随机。
     *
     * @throws IOException 启动失败
     */
    LocalHttpServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
    }

    /**
     * 注册一个路径处理器。
     *
     * @param path    路径
     * @param handler 处理器
     */
    void route(String path, Consumer<HttpExchange> handler) {
        server.createContext(path, exchange -> {
            try {
                received.add(Recorded.of(exchange));
                handler.accept(exchange);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            } finally {
                exchange.close();
            }
        });
    }

    /**
     * 注册一个返回固定状态码、响应头与响应体的路径。
     *
     * @param path    路径
     * @param status  状态码
     * @param headers 响应头
     * @param body    响应体文本
     */
    void respond(String path, int status, Map<String, String> headers, String body) {
        route(path, exchange -> {
            headers.forEach((name, value) -> exchange.getResponseHeaders().add(name, value));
            byte[] bytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
            try {
                exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
                if (bytes.length > 0) {
                    try (OutputStream out = exchange.getResponseBody()) {
                        out.write(bytes);
                    }
                }
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }

    /**
     * 注册一个延迟后响应的路径。
     *
     * @param path         路径
     * @param delayMillis  延迟毫秒数
     * @param status       状态码
     * @param body         响应体文本
     */
    void respondAfterDelay(String path, long delayMillis, int status, String body) {
        route(path, exchange -> {
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            try {
                exchange.sendResponseHeaders(status, bytes.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }

    /**
     * 注册一个返回 302 重定向的路径。
     *
     * @param path   路径
     * @param target 重定向目标
     */
    void redirect(String path, String target) {
        route(path, exchange -> {
            exchange.getResponseHeaders().add("Location", target);
            try {
                exchange.sendResponseHeaders(302, -1);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }

    /**
     * 注册一个回显请求的路径：把请求方法、请求头与请求体原样返回。
     *
     * @param path 路径
     */
    void echo(String path) {
        route(path, exchange -> {
            try {
                echoInto(exchange);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }

    private void echoInto(HttpExchange exchange) throws IOException {
        byte[] requestBody = exchange.getRequestBody().readAllBytes();
        StringBuilder builder = new StringBuilder();
        builder.append("{\"method\":\"").append(exchange.getRequestMethod()).append('"');
        builder.append(",\"path\":\"").append(exchange.getRequestURI().getPath()).append('"');
        builder.append(",\"query\":\"").append(
                exchange.getRequestURI().getQuery() == null ? "" : exchange.getRequestURI().getQuery())
                .append('"');
        builder.append(",\"body\":\"").append(new String(requestBody, StandardCharsets.UTF_8))
                .append('"');
        exchange.getRequestHeaders().forEach((name, values) -> builder.append(",\"h_")
                .append(name.toLowerCase()).append("\":\"")
                .append(values.isEmpty() ? "" : values.get(0)).append('"'));
        builder.append('}');
        byte[] bytes = builder.toString().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    /**
     * 获取服务的基础地址。
     *
     * @return 基础地址，如 {@code http://127.0.0.1:12345}
     */
    String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /**
     * 拼出完整地址。
     *
     * @param path 路径
     * @return 完整地址
     */
    String url(String path) {
        return baseUrl() + path;
    }

    /**
     * 获取收到的全部请求。
     *
     * @return 请求记录
     */
    List<Recorded> received() {
        return List.copyOf(received);
    }

    /**
     * 获取第 n 个收到的请求。
     *
     * @param index 序号，从 0 开始
     * @return 请求记录
     */
    Recorded received(int index) {
        return received.get(index);
    }

    /**
     * 已收到的请求数。
     *
     * @return 请求数
     */
    int requestCount() {
        return received.size();
    }

    @Override
    public void close() {
        server.stop(0);
    }

    /**
     * 一条收到的请求记录。
     *
     * @param method  请求方法
     * @param path    路径
     * @param query   查询串
     * @param headers 请求头
     * @param body    请求体
     */
    record Recorded(String method, String path, String query,
                    Map<String, List<String>> headers, String body) {

        static Recorded of(HttpExchange exchange) throws IOException {
            byte[] bytes = exchange.getRequestBody().readAllBytes();
            return new Recorded(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                    exchange.getRequestURI().getQuery(),
                    Map.copyOf(exchange.getRequestHeaders()),
                    new String(bytes, StandardCharsets.UTF_8));
        }

        /**
         * 取请求头的第一个值（大小写不敏感）。
         *
         * @param name 请求头名
         * @return 第一个值；不存在时为 null
         */
        String firstHeader(String name) {
            for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(name) && !entry.getValue().isEmpty()) {
                    return entry.getValue().get(0);
                }
            }
            return null;
        }
    }
}
