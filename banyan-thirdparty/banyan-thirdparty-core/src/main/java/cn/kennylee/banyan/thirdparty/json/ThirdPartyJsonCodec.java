package cn.kennylee.banyan.thirdparty.json;

/**
 * 第三方 HTTP 防腐层的 JSON 编解码接口：请求体的序列化与响应体的反序列化。
 *
 * <p>与 {@code commons-spring} 的同名接口签名不同（本接口用 {@link TypeReference}
 * 并返回带类型的值），因此改名为 {@code ThirdPartyJsonCodec} 以免混淆；
 * Spring 装配层用适配器桥接两者。</p>
 *
 * <p>核心模块只定义本接口，不提供默认实现（核心模块不引入 JSON 库）；
 * 默认实现由 Spring 装配模块提供。使用方可全局或按第三方替换。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public interface ThirdPartyJsonCodec {

    /**
     * 把对象序列化为 JSON 文本。
     *
     * @param value 待序列化对象，可为 null
     * @return JSON 文本
     */
    String toJson(Object value);

    /**
     * 把 JSON 文本反序列化为指定类型。
     *
     * @param json JSON 文本
     * @param type 目标类型
     * @param <T>  目标类型
     * @return 反序列化结果
     */
    <T> T fromJson(String json, Class<T> type);

    /**
     * 把 JSON 文本反序列化为带泛型参数的类型。
     *
     * @param json JSON 文本
     * @param type 目标类型（含泛型参数）
     * @param <T>  目标类型
     * @return 反序列化结果
     */
    <T> T fromJson(String json, TypeReference<T> type);
}
