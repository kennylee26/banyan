package cn.kennylee.banyan.spring.gateway.support;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 媒体类型三分判定测试：文本 / 流式 / 二进制。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ContentKindTest {

    /** text/* 一律视为文本，包括源实现漏判的 text/csv。 */
    @Test
    void textTypesAreText() {
        // when
        ContentKind plain = ContentKind.of(MediaType.TEXT_PLAIN);
        ContentKind csv = ContentKind.of(MediaType.parseMediaType("text/csv"));
        ContentKind html = ContentKind.of(MediaType.TEXT_HTML);
        ContentKind xml = ContentKind.of(MediaType.TEXT_XML);

        // then
        assertThat(plain).isEqualTo(ContentKind.TEXT);
        assertThat(csv).isEqualTo(ContentKind.TEXT);
        assertThat(html).isEqualTo(ContentKind.TEXT);
        assertThat(xml).isEqualTo(ContentKind.TEXT);
    }

    /** 流式类型单独归类：text/event-stream 与 application/stream+json。 */
    @Test
    void streamingTypesAreStream() {
        // when
        ContentKind eventStream = ContentKind.of(MediaType.TEXT_EVENT_STREAM);
        ContentKind streamJson = ContentKind.of(MediaType.parseMediaType("application/stream+json"));

        // then
        assertThat(eventStream).isEqualTo(ContentKind.STREAM);
        assertThat(streamJson).isEqualTo(ContentKind.STREAM);
    }

    /** 源实现白名单里的 application/* 文本类型仍判为文本。 */
    @Test
    void applicationTextTypesAreText() {
        // when
        ContentKind json = ContentKind.of(MediaType.APPLICATION_JSON);
        ContentKind ldJson = ContentKind.of(MediaType.parseMediaType("application/ld+json"));
        ContentKind xml = ContentKind.of(MediaType.APPLICATION_XML);
        ContentKind atomXml = ContentKind.of(MediaType.parseMediaType("application/atom+xml"));
        ContentKind form = ContentKind.of(MediaType.APPLICATION_FORM_URLENCODED);
        ContentKind withCharset = ContentKind.of(MediaType.parseMediaType("application/json;charset=UTF-8"));

        // then
        assertThat(json).isEqualTo(ContentKind.TEXT);
        assertThat(ldJson).isEqualTo(ContentKind.TEXT);
        assertThat(xml).isEqualTo(ContentKind.TEXT);
        assertThat(atomXml).isEqualTo(ContentKind.TEXT);
        assertThat(form).isEqualTo(ContentKind.TEXT);
        assertThat(withCharset).isEqualTo(ContentKind.TEXT);
    }

    /** multipart、octet-stream、图片类型判为二进制。 */
    @Test
    void binaryTypesAreBinary() {
        // when
        ContentKind multipart = ContentKind.of(MediaType.MULTIPART_FORM_DATA);
        ContentKind octet = ContentKind.of(MediaType.APPLICATION_OCTET_STREAM);
        ContentKind png = ContentKind.of(MediaType.IMAGE_PNG);

        // then
        assertThat(multipart).isEqualTo(ContentKind.BINARY);
        assertThat(octet).isEqualTo(ContentKind.BINARY);
        assertThat(png).isEqualTo(ContentKind.BINARY);
    }

    /** 无 Content-Type 或非法 Content-Type 判为二进制，不抛异常。 */
    @Test
    void missingOrInvalidContentTypeIsBinary() {
        // when
        ContentKind missing = ContentKind.of((MediaType) null);
        ContentKind blank = ContentKind.of((String) null);
        ContentKind blankString = ContentKind.of("  ");
        ContentKind invalid = ContentKind.of("not a media type");

        // then
        assertThat(missing).isEqualTo(ContentKind.BINARY);
        assertThat(blank).isEqualTo(ContentKind.BINARY);
        assertThat(blankString).isEqualTo(ContentKind.BINARY);
        assertThat(invalid).isEqualTo(ContentKind.BINARY);
    }

    /** 字符串入口与 MediaType 入口判定一致。 */
    @Test
    void stringEntryMatchesMediaTypeEntry() {
        // when
        ContentKind fromString = ContentKind.of("application/json;charset=UTF-8");
        ContentKind fromMediaType = ContentKind.of(MediaType.parseMediaType("application/json;charset=UTF-8"));

        // then
        assertThat(fromString).isEqualTo(fromMediaType);
    }
}
