package com.echogallery.material;

import java.net.IDN;
import java.net.MalformedURLException;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class MaterialLinkValidator {
    private MaterialLinkValidator() {}

    public static MaterialLinkInput required(MaterialLinkInput input) {
        if (input == null) throw bad("請填寫素材網址");
        String url = clean(input.url());
        String label = clean(input.label());
        String note = clean(input.note());
        if (url == null || url.length() > 2048 || label != null && label.length() > 255 || note != null && note.length() > 2000) {
            throw bad("素材網址、名稱或備註超過長度限制");
        }
        try {
            var uri = URI.create(url);
            if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
                throw bad("素材必須是完整的 http 或 https 網址");
            }
            if (uri.getHost() == null) {
                // URI 不將中文網域視為 host；僅轉換網域供驗證，保存時仍保留原始網址。
                String host = IDN.toASCII(uri.toURL().getHost(), IDN.USE_STD3_ASCII_RULES);
                if (host.isEmpty() || URI.create("http://" + host).getHost() == null) {
                    throw bad("素材必須是完整的 http 或 https 網址");
                }
            }
        } catch (IllegalArgumentException | MalformedURLException exception) {
            throw bad("素材必須是完整的 http 或 https 網址");
        }
        return new MaterialLinkInput(url, label, note);
    }

    public static MaterialLinkInput optional(MaterialLinkInput input) {
        return input == null ? null : required(input);
    }

    private static String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private static ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
}
