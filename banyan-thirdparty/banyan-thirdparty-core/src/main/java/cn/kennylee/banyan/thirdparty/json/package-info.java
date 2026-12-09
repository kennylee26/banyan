/**
 * JSON 编解码契约：只读 JSON 树、按第三方生效的 JSON 约定与可替换的编解码接口。
 *
 * <p>只读 JSON 树为纯 JDK 实现，只做取值与类型转换，不做序列化，供成功判定与错误分类使用；
 * 完整序列化与反序列化交给编解码接口，默认实现由 Spring 装配模块提供。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
package cn.kennylee.banyan.thirdparty.json;
