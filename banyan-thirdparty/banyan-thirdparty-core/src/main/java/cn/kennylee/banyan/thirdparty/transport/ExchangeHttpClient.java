package cn.kennylee.banyan.thirdparty.transport;

/**
 * 把请求字节送出、把响应字节取回的传输契约。
 *
 * <p>传输实现只负责三件事：按待发请求发出请求；把响应状态码、响应头、响应体字节
 * 填入原始响应；失败时抛出 {@link TransportException} 并保留原始异常。</p>
 *
 * <p>传输实现 MUST NOT 解析响应体、判定业务码、输出交换日志、做重试。
 * 耗时由调用流程在调用本接口前后测量，因此任何自定义传输都自动获得耗时。</p>
 *
 * <p>核心模块提供基于 JDK 自带 HTTP 客户端的默认实现；使用方可全局或按第三方替换。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@FunctionalInterface
public interface ExchangeHttpClient {

    /**
     * 发送一次请求并取回原始响应。
     *
     * @param request 待发请求，含方法、已编码查询串的绝对地址、多值头、请求体字节与超时
     * @return 原始响应，含状态码、多值头、响应体字节与「未保留响应体」标记
     * @throws TransportException 传输失败；归类为读取超时、连接失败或其它
     */
    RawResponse send(RawRequest request);
}
