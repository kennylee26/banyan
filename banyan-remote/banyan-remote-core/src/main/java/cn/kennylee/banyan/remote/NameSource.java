package cn.kennylee.banyan.remote;

/**
 * 服务名的来源，用于注册日志。
 *
 * @author kennylee
 * @since 0.1.0
 */
public enum NameSource {

    /**
     * 注解里显式填写。
     */
    ANNOTATION,

    /**
     * 按服务配置。
     */
    YAML,

    /**
     * 按包名截取。
     */
    PACKAGE,

    /**
     * 未解析：纯服务端接口不需要服务名。
     */
    NONE
}
