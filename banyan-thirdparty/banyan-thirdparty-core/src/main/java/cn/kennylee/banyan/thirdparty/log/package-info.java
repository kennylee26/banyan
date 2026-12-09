/**
 * 交换日志契约：摘要、请求头、报文三层级别，15 个情景全留痕，日志输出可替换。
 *
 * <p>日志中的敏感头按配置脱敏、报文按上限截断；任何级别下都不输出原始敏感头值。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
package cn.kennylee.banyan.thirdparty.log;
