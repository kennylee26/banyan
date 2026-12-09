/**
 * 调用失败的分类模型与异常类型：服务器类失败与业务类失败两分，保留第三方原始码与原始消息。
 *
 * <p>异常消息与文本输出只含摘要，不含请求头、响应头与报文；需要原始报文时从异常携带的快照取。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
package cn.kennylee.banyan.thirdparty.failure;
