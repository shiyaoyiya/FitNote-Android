package com.fitnote.modules.sharing;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 旧分享链接的 H5 落地页。链接分享渠道已整体下线：任何旧链接统一返回「链接分享已下线」占位页。
 */
@RestController
public class SharePageController {

    @Value("${fitnote.share.app-download-url:http://47.106.64.79:814/fitnote/fitnote-1.2.2.apk}")
    private String appDownloadUrl;

    @GetMapping(value = "/share/template/{code}", produces = "text/html;charset=UTF-8")
    public String templatePage(@PathVariable String code) {
        return offlinePage();
    }

    @GetMapping(value = "/share/plan/{code}", produces = "text/html;charset=UTF-8")
    public String planPage(@PathVariable String code) {
        return offlinePage();
    }

    @GetMapping(value = {"/s/{code}", "/s/{code}/"}, produces = "text/html;charset=UTF-8")
    public String shortPage(@PathVariable String code) {
        return offlinePage();
    }

    private String offlinePage() {
        String body = "<div class=\"card\"><div class=\"title\">链接分享已下线</div>"
                + "<p class=\"hint\">FitNote 已不再提供链接分享。请让好友使用 App 内的「文本分享」把内容发给你，"
                + "在「导入模板」或「交换分化计划文本」里粘贴导入。</p>"
                + "<a class=\"btn ghost\" href=\"" + escape(appDownloadUrl) + "\">下载 FitNote</a></div>";
        return page("FitNote 分享", body);
    }

    private String page(String title, String body) {
        return "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>" + escape(title) + "</title>"
                + "<style>"
                + "body{margin:0;padding:24px 16px;background:#f3f5f9;color:#1b2233;"
                + "font-family:-apple-system,BlinkMacSystemFont,'PingFang SC','Microsoft YaHei',sans-serif;}"
                + ".card{max-width:520px;margin:0 auto;background:#fff;border-radius:20px;padding:20px;"
                + "box-shadow:0 10px 30px rgba(20,30,60,.08);}"
                + ".title{font-size:22px;font-weight:700;}"
                + ".btn{display:block;text-align:center;margin-top:14px;padding:13px 16px;border-radius:14px;"
                + "background:#378BFF;color:#fff;text-decoration:none;font-size:15px;font-weight:600;}"
                + ".btn.ghost{background:#eef3fb;color:#378BFF;}"
                + ".hint{font-size:13px;color:#7a8499;margin:12px 0 0;line-height:1.7;}"
                + "</style></head><body>" + body + "</body></html>";
    }

    private String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
