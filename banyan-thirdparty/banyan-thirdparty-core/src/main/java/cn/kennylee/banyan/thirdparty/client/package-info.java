/**
 * 第三方客户端的定义与调用入口：每个第三方声明自己的差异，公共行为由固定流程保证。
 *
 * <p>本包不提供供继承的客户端基类；每个第三方用一个 definition 声明地址、鉴权、签名、
 * 成功判定、错误分类、响应解包、JSON 约定、重试、降级与日志选项。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
package cn.kennylee.banyan.thirdparty.client;
