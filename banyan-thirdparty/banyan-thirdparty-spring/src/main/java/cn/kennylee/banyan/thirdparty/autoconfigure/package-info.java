/**
 * 第三方 HTTP 防腐层的 Spring 装配：配置属性、自动配置与缺类降级。
 *
 * <p>自动配置注册传输、重试策略、JSON 编解码、日志输出与客户端工厂，全部让位于
 * 使用方自定义的同类型 bean；总开关关闭时不注册任何 bean；缺必需类时跳过并告警。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
package cn.kennylee.banyan.thirdparty.autoconfigure;
