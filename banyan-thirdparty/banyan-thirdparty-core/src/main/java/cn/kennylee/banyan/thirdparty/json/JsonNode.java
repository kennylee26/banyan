package cn.kennylee.banyan.thirdparty.json;

import java.math.BigDecimal;
import java.util.List;

/**
 * 只读 JSON 树：按字段或索引取值，不提供序列化。
 *
 * <p>纯 JDK 实现，供成功判定与错误分类函数读取响应体中的字段，避免核心模块引入 JSON 库。
 * 所有取值方法都不抛异常：字段不存在、值为 null、值无法转换时返回默认值或标记不存在，
 * 因此分类与判定函数不会因响应体形态异常而崩溃。</p>
 *
 * <p>节点不可变，可安全复用。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public interface JsonNode {

    /**
     * 按字段名取子节点。字段不存在、当前节点不是对象、或字段值为 null 时返回缺失节点。
     *
     * @param fieldName 字段名
     * @return 子节点；不存在时为缺失节点
     */
    JsonNode path(String fieldName);

    /**
     * 按索引取数组元素。索引越界、当前节点不是数组时返回缺失节点。
     *
     * @param index 索引，从 0 开始
     * @return 数组元素；不存在时为缺失节点
     */
    JsonNode get(int index);

    /**
     * 读取为字符串。缺失、值为 null、数字与布尔按原样转为字符串。
     *
     * @return 字符串值；缺失或 null 时为 null
     */
    String asText();

    /**
     * 读取为整数。无法转换时返回 0。
     *
     * @return 整数值；无法转换时为 0
     */
    int asInt();

    /**
     * 读取为长整数。无法转换时返回 0。
     *
     * @return 长整数值；无法转换时为 0
     */
    long asLong();

    /**
     * 读取为布尔。无法转换时返回 false。
     *
     * @return 布尔值；无法转换时为 false
     */
    boolean asBoolean();

    /**
     * 读取为小数。无法转换时返回 null。
     *
     * @return 小数值；无法转换时为 null
     */
    BigDecimal asDecimal();

    /**
     * 把当前节点还原为 JSON 文本，供解包函数交给 JSON 编解码反序列化。
     *
     * <p>缺失节点返回 {@code null}；字符串与数字节点返回其字面文本。</p>
     *
     * @return JSON 文本；缺失节点为 null
     */
    String toJson();

    /**
     * 是否缺失：字段不存在、值为 null、解析失败。
     *
     * @return true 表示缺失
     */
    boolean isMissing();

    /**
     * 是否对象。
     *
     * @return true 表示当前节点是对象
     */
    boolean isObject();

    /**
     * 是否数组。
     *
     * @return true 表示当前节点是数组
     */
    boolean isArray();

    /**
     * 子元素个数。对象为字段数，数组为元素数，其它为 0。
     *
     * @return 子元素个数
     */
    int size();

    /**
     * 字段名列表，保留 JSON 中的出现顺序。缺失节点与非对象节点返回空列表。
     *
     * @return 字段名列表
     */
    List<String> fieldNames();
}
