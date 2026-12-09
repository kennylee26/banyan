package cn.kennylee.banyan.thirdparty.exchange;

/**
 * 请求体的形态。
 *
 * @author kennylee
 * @since 0.1.0
 */
public enum BodyForm {

    /** 无请求体。 */
    NONE,

    /** JSON 对象请求体，由 JSON 编解码序列化；入参可为 bean、Map、List。 */
    JSON,

    /** 原始文本请求体，内容原样发出，不序列化。 */
    TEXT,

    /** 表单键值对请求体。 */
    FORM
}
