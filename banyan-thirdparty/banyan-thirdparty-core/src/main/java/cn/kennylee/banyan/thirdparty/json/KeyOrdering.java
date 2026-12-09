package cn.kennylee.banyan.thirdparty.json;

/**
 * 序列化时属性与 Map 键的排序方式。
 *
 * <p>签名覆盖序列化后的 JSON 文本时，键序是签名输入的一部分：例如「按 key 升序拼 JSON 后算 MD5」。
 * 这类第三方需要 {@link #NATURAL}。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public enum KeyOrdering {

    /** 按声明顺序输出（默认）。 */
    INSERTION,

    /** 按键名自然升序输出。 */
    NATURAL
}
