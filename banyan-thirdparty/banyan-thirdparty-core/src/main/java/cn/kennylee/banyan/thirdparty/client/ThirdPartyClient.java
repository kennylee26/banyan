package cn.kennylee.banyan.thirdparty.client;

import cn.kennylee.banyan.thirdparty.exchange.ExchangeResult;
import cn.kennylee.banyan.thirdparty.exchange.HttpRequestSpec;
import cn.kennylee.banyan.thirdparty.json.TypeReference;

/**
 * 一个第三方平台的 HTTP 客户端。
 *
 * <p>每个第三方用自己的 definition 声明差异（基础地址、鉴权、签名、成功判定、错误分类、
 * 响应解包、JSON 约定、重试、降级、日志选项）；请求组装、鉴权与签名的调用时机、发送与计时、
 * 判定、解码、快照、日志、重试、降级由所有客户端共享的同一条流程保证。</p>
 *
 * <p>本接口不提供供继承的基类；调用方通过 {@link ThirdPartyClients#builder(String)} 构造实现。</p>
 *
 * <p>第一期只有阻塞式调用。重试退避期间占用调用线程，需要并发时由使用方用自己的线程池包一层。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public interface ThirdPartyClient {

    /**
     * 获取客户端名称。
     *
     * @return 客户端名称
     */
    String name();

    /**
     * 发起调用并把响应体还原为指定类型。
     *
     * @param spec 请求描述
     * @param type 目标类型
     * @param <T>  目标类型
     * @return 结果对象，含业务数据与交换快照
     * @throws cn.kennylee.banyan.thirdparty.failure.ThirdPartyException 调用失败
     */
    <T> ExchangeResult<T> execute(HttpRequestSpec spec, Class<T> type);

    /**
     * 发起调用并把响应体还原为带泛型参数的类型。
     *
     * @param spec 请求描述
     * @param type 带泛型参数的目标类型
     * @param <T>  目标类型
     * @return 结果对象
     * @throws cn.kennylee.banyan.thirdparty.failure.ThirdPartyException 调用失败
     */
    <T> ExchangeResult<T> execute(HttpRequestSpec spec, TypeReference<T> type);

    /**
     * 发起调用并返回原始文本，不做 JSON 反序列化。
     *
     * @param spec 请求描述
     * @return 结果对象，业务数据为响应体文本
     * @throws cn.kennylee.banyan.thirdparty.failure.ThirdPartyException 调用失败
     */
    ExchangeResult<String> executeForText(HttpRequestSpec spec);

    /**
     * 发起调用并返回二进制字节。快照只记字节数、不保存内容。
     *
     * @param spec 请求描述
     * @return 结果对象，业务数据为响应体字节
     * @throws cn.kennylee.banyan.thirdparty.failure.ThirdPartyException 调用失败
     */
    ExchangeResult<byte[]> executeForBytes(HttpRequestSpec spec);

    /**
     * 发起调用，不解析响应体。
     *
     * @param spec 请求描述
     * @return 结果对象，业务数据为 null
     * @throws cn.kennylee.banyan.thirdparty.failure.ThirdPartyException 调用失败
     */
    ExchangeResult<Void> execute(HttpRequestSpec spec);
}
