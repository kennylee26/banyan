/**
 * 把请求字节送出、把响应字节取回的传输契约。
 *
 * <p>传输实现不解析响应体、不判定业务码、不打交换日志、不做重试；耗时由调用流程测量。
 * 核心模块提供基于 JDK 自带 HTTP 客户端的默认实现，使用方可全局或按第三方替换。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
package cn.kennylee.banyan.thirdparty.transport;
