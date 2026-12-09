package cn.kennylee.banyan.thirdparty.failure;

import java.util.Objects;

/**
 * 一次失败的分类与第三方原始信息。
 *
 * <p>第三方原始码以字符串原样保存，不做转换或归一化；原始消息原样保留，
 * 供排查时与第三方核对。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class Failure {

    /** 失败类别。 */
    private final FailureCategory category;

    /** 第三方原始业务码，字符串原样。 */
    private final String vendorCode;

    /** 第三方原始消息。 */
    private final String vendorMessage;

    /** 自定义标签，仅自定义类别使用。 */
    private final String customTag;

    private Failure(FailureCategory category, String vendorCode, String vendorMessage, String customTag) {
        this.category = Objects.requireNonNull(category, "失败类别不能为空");
        this.vendorCode = vendorCode;
        this.vendorMessage = vendorMessage;
        this.customTag = customTag;
    }

    /**
     * 构造只有类别的失败。
     *
     * @param category 失败类别，非空
     * @return 失败对象
     */
    public static Failure of(FailureCategory category) {
        return new Failure(category, null, null, null);
    }

    /**
     * 构造带第三方原始码与消息的失败。
     *
     * @param category      失败类别，非空
     * @param vendorCode    第三方原始业务码；数字会被转为字符串
     * @param vendorMessage 第三方原始消息
     * @return 失败对象
     */
    public static Failure of(FailureCategory category, Object vendorCode, String vendorMessage) {
        return new Failure(category, vendorCode == null ? null : String.valueOf(vendorCode),
                vendorMessage, null);
    }

    /**
     * 构造带自定义标签的失败，类别为自定义。
     *
     * @param customTag     自定义标签，表达第三方特有语义
     * @param vendorCode    第三方原始业务码；数字会被转为字符串
     * @param vendorMessage 第三方原始消息
     * @return 失败对象
     */
    public static Failure ofCustom(String customTag, Object vendorCode, String vendorMessage) {
        return new Failure(FailureCategory.CUSTOM, vendorCode == null ? null : String.valueOf(vendorCode),
                vendorMessage, customTag);
    }

    /**
     * 获取失败类别。
     *
     * @return 失败类别
     */
    public FailureCategory getCategory() {
        return category;
    }

    /**
     * 是否服务器类失败。
     *
     * @return true 表示第三方没有给出有效业务应答
     */
    public boolean isServerSide() {
        return category.isServerSide();
    }

    /**
     * 获取第三方原始业务码。
     *
     * @return 原始业务码；第三方未给出时为 null
     */
    public String getVendorCode() {
        return vendorCode;
    }

    /**
     * 获取第三方原始消息。
     *
     * @return 原始消息；第三方未给出时为 null
     */
    public String getVendorMessage() {
        return vendorMessage;
    }

    /**
     * 获取自定义标签。
     *
     * @return 自定义标签；非自定义类别时为 null
     */
    public String getCustomTag() {
        return customTag;
    }

    @Override
    public String toString() {
        return "Failure{category=" + category + ", vendorCode=" + vendorCode
                + ", customTag=" + customTag + '}';
    }
}
