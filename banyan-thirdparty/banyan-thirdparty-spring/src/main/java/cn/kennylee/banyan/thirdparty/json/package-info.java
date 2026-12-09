/**
 * 默认 JSON 编解码：把 core 的编解码接口适配到 commons-spring 的 Jackson 实现，
 * 并按每个第三方的 JSON 约定构造实例。
 *
 * <p>命名策略只作用于未显式指定 JSON 名的属性；显式名字不被覆盖。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
package cn.kennylee.banyan.thirdparty.json;
