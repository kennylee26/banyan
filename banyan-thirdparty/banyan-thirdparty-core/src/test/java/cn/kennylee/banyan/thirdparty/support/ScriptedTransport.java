package cn.kennylee.banyan.thirdparty.support;

import cn.kennylee.banyan.thirdparty.transport.ExchangeHttpClient;
import cn.kennylee.banyan.thirdparty.transport.RawRequest;
import cn.kennylee.banyan.thirdparty.transport.RawResponse;
import cn.kennylee.banyan.thirdparty.transport.TransportException;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 脚本化传输替身：按调用序号返回预设响应或抛预设异常，并记录收到的待发请求。
 *
 * <p>只用于测试。替身不提供耗时，耗时由调用流程测量。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class ScriptedTransport implements ExchangeHttpClient {

    /** 按调用序号排列的应答脚本。 */
    private final List<Step> steps = new ArrayList<>();

    /** 收到的待发请求。 */
    private final List<RawRequest> requests = new ArrayList<>();

    /** 每次调用前的钩子，可用于在调用时改写请求或记录状态。 */
    private Consumer<RawRequest> beforeSend = request -> {
    };

    /**
     * 追加一步：返回预设响应。
     *
     * @param status  响应状态码
     * @param headers 响应头
     * @param body    响应体文本，按 UTF-8 编码
     * @return 本替身
     */
    public ScriptedTransport respond(int status, Map<String, List<String>> headers, String body) {
        steps.add(Step.response(RawResponse.builder()
                .status(status)
                .headers(headers == null ? Map.of() : headers)
                .body(body == null ? null : body.getBytes(StandardCharsets.UTF_8))
                .build()));
        return this;
    }

    /**
     * 追加一步：返回预设响应体，状态码 200，无响应头。
     *
     * @param body 响应体文本
     * @return 本替身
     */
    public ScriptedTransport respondOk(String body) {
        return respond(200, Map.of("Content-Type", List.of("application/json")), body);
    }

    /**
     * 追加一步：返回二进制响应体。
     *
     * @param status 响应状态码
     * @param body   响应体字节
     * @return 本替身
     */
    public ScriptedTransport respondBytes(int status, byte[] body) {
        steps.add(Step.response(RawResponse.builder().status(status).body(body).build()));
        return this;
    }

    /**
     * 追加一步：返回标记为未保留响应体的响应。
     *
     * @param status 响应状态码
     * @return 本替身
     */
    public ScriptedTransport respondWithoutBody(int status) {
        steps.add(Step.response(RawResponse.builder().status(status).bodyOmitted(true).build()));
        return this;
    }

    /**
     * 追加一步：抛出预设异常。
     *
     * @param cause 要抛出的异常
     * @return 本替身
     */
    public ScriptedTransport failWith(Throwable cause) {
        steps.add(Step.failure(cause));
        return this;
    }

    /**
     * 设置每次调用前的钩子。
     *
     * @param hook 钩子，接收待发请求
     * @return 本替身
     */
    public ScriptedTransport beforeSend(Consumer<RawRequest> hook) {
        this.beforeSend = hook;
        return this;
    }

    @Override
    public RawResponse send(RawRequest request) {
        requests.add(request);
        beforeSend.accept(request);
        int index = requests.size() - 1;
        if (index >= steps.size()) {
            throw new IllegalStateException("脚本已用尽，第 " + (index + 1) + " 次调用没有预设应答");
        }
        Step step = steps.get(index);
        if (step.cause != null) {
            throw step.cause instanceof TransportException transportException
                    ? transportException
                    : TransportException.of(step.cause);
        }
        return step.response;
    }

    /**
     * 获取收到的全部待发请求。
     *
     * @return 待发请求列表，按调用顺序
     */
    public List<RawRequest> requests() {
        return List.copyOf(requests);
    }

    /**
     * 获取第 n 次调用收到的待发请求。
     *
     * @param index 调用序号，从 0 开始
     * @return 待发请求
     */
    public RawRequest request(int index) {
        return requests.get(index);
    }

    /**
     * 已收到的调用次数。
     *
     * @return 调用次数
     */
    public int callCount() {
        return requests.size();
    }

    /**
     * 把某次调用的待发请求头整理为单值映射，便于断言。
     *
     * @param index 调用序号，从 0 开始
     * @return 头名到第一个值的映射
     */
    public Map<String, String> firstHeaders(int index) {
        Map<String, String> result = new LinkedHashMap<>();
        request(index).getHeaders().forEach((name, values) ->
                result.put(name, values.isEmpty() ? null : values.get(0)));
        return result;
    }

    /** 一步应答。 */
    private static final class Step {

        private final RawResponse response;

        private final Throwable cause;

        private Step(RawResponse response, Throwable cause) {
            this.response = response;
            this.cause = cause;
        }

        private static Step response(RawResponse response) {
            return new Step(response, null);
        }

        private static Step failure(Throwable cause) {
            return new Step(null, cause);
        }
    }
}
