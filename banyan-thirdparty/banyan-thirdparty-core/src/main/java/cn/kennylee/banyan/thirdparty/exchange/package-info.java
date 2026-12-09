/**
 * 一次调用的请求与产出：业务侧的请求描述、可修改的待发请求、交换快照、尝试记录与结果对象。
 *
 * <p>请求描述不可变，供业务侧复用；待发请求每次尝试重新生成，供鉴权与签名函数修改；
 * 快照同时保存原始头与脱敏头，成功结果与失败异常共用同一份快照。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
package cn.kennylee.banyan.thirdparty.exchange;
