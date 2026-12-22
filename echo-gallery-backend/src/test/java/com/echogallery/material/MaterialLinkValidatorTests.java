package com.echogallery.material;

import static org.assertj.core.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class MaterialLinkValidatorTests {
    @Test
    void preservesQueryAndFragmentAndNormalizesOnlyOuterWhitespace() {
        var result = MaterialLinkValidator.required(new MaterialLinkInput(
                "  https://example.com/card/75?from=all&theme=all#part  ", " 名稱 ", " 兩行\n備註 "));
        assertThat(result).isEqualTo(new MaterialLinkInput("https://example.com/card/75?from=all&theme=all#part", "名稱", "兩行\n備註"));
        assertThat(MaterialLinkValidator.required(new MaterialLinkInput("http://localhost:5173/card/1", " ", " ")))
                .isEqualTo(new MaterialLinkInput("http://localhost:5173/card/1", null, null));
        assertThat(MaterialLinkValidator.optional(null)).isNull();
    }

    @Test
    void acceptsInternationalizedHostsWithoutRewritingTheUrl() {
        for (String url : List.of(
                "https://例子.測試/文章?from=all&theme=中文&theme=all&encoded=%2F+a#段落",
                "https://xn--fsqu00a.xn--g6w251d/文章?x=1#段落",
                "https://例子.測試:8443/文章?x=1#段落",
                "https://帳號:密碼@例子.測試/文章",
                "http://[::1]:5173/card/75?from=all#part")) {
            assertThat(MaterialLinkValidator.required(new MaterialLinkInput("  " + url + "  ", null, null)))
                    .isEqualTo(new MaterialLinkInput(url, null, null));
        }
    }

    @Test
    void rejectsRelativeUnsafeMalformedAndOverlongValues() {
        for (String url : List.of("", "/card/123", "//example.com/card/1", "javascript:alert(1)", "file:///tmp/a", "https://", "https://exa mple.com", "https:例子.測試", "https://例 子.測試", "https://例子.測試:abc/", "https://_例子.測試/", "https://-例子.測試/", "https://例子.測試/錯誤%ZZ", "https://example.com/" + "a".repeat(2048))) {
            assertThatThrownBy(() -> MaterialLinkValidator.required(new MaterialLinkInput(url, null, null)))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            failure -> assertThat(failure.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        }
        assertThatThrownBy(() -> MaterialLinkValidator.required(new MaterialLinkInput("https://example.com", "a".repeat(256), null)))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> MaterialLinkValidator.required(new MaterialLinkInput("https://example.com", null, "a".repeat(2001))))
                .isInstanceOf(ResponseStatusException.class);
    }
}
