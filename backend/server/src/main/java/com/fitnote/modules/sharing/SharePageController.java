package com.fitnote.modules.sharing;

import com.fitnote.common.BusinessException;
import com.fitnote.modules.plan.service.PlanSquareService;
import com.fitnote.modules.plan.vo.PlanActionVO;
import com.fitnote.modules.plan.vo.PlanDayVO;
import com.fitnote.modules.plan.vo.PlanDetailVO;
import com.fitnote.modules.template.service.SharedTemplateService;
import com.fitnote.modules.template.vo.TemplateDetailVO;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 分享链接的 H5 极简预览页（未安装 App 时落地）：展示内容摘要 + 下载引导 + 「在 FitNote 中打开」。
 * 仅渲染已通过详情校验的内容；失效 / 复核中返回错误提示页。
 */
@RestController
@RequiredArgsConstructor
public class SharePageController {

    private final SharedTemplateService templateService;
    private final PlanSquareService planSquareService;

    @Value("${fitnote.share.app-download-url:http://47.106.64.79:814/fitnote/fitnote-1.2.2.apk}")
    private String appDownloadUrl;

    @GetMapping(value = "/share/template/{code}", produces = "text/html;charset=UTF-8")
    public String templatePage(@PathVariable String code) {
        try {
            return renderTemplate(templateService.detailByCode(code), code);
        } catch (BusinessException e) {
            return errorPage(e.getMessage());
        }
    }

    @GetMapping(value = "/share/plan/{code}", produces = "text/html;charset=UTF-8")
    public String planPage(@PathVariable String code) {
        try {
            return renderPlan(planSquareService.detailByCode(code), code);
        } catch (BusinessException e) {
            return errorPage(e.getMessage());
        }
    }

    private String renderTemplate(TemplateDetailVO vo, String code) {
        StringBuilder body = new StringBuilder();
        body.append(cardHead(vo.getName(), vo.getUserName(), null));
        if (vo.getDescription() != null && !vo.getDescription().isBlank()) {
            body.append("<p class=\"desc\">").append(escape(vo.getDescription())).append("</p>");
        }
        body.append("<div class=\"stat\">")
                .append("<span>").append(vo.getActionCount() == null ? 0 : vo.getActionCount()).append(" 个动作</span>")
                .append("<span>").append(vo.getTotalSets() == null ? 0 : vo.getTotalSets()).append(" 组</span>")
                .append("</div>");
        body.append(cardFoot("fitnote://share/template/" + escape(code)));
        return page(vo.getName() + " · FitNote 模板分享", body.toString());
    }

    private String renderPlan(PlanDetailVO vo, String code) {
        StringBuilder body = new StringBuilder();
        String badge = "weekly".equals(vo.getMode()) ? "周计划" : "循环 " + (vo.getLength() == null ? 0 : vo.getLength()) + " 天";
        body.append(cardHead(vo.getName(), vo.getUserName(), badge));
        if (vo.getDescription() != null && !vo.getDescription().isBlank()) {
            body.append("<p class=\"desc\">").append(escape(vo.getDescription())).append("</p>");
        }
        body.append("<div class=\"stat\">")
                .append("<span>").append(vo.getActionCount() == null ? 0 : vo.getActionCount()).append(" 个动作</span>")
                .append("<span>").append(vo.getTotalSets() == null ? 0 : vo.getTotalSets()).append(" 组</span>")
                .append("</div>");
        List<PlanDayVO> days = vo.getDays();
        if (days != null && !days.isEmpty()) {
            body.append("<div class=\"days\">");
            for (PlanDayVO d : days) {
                body.append("<div class=\"day\"><div class=\"day-title\">第 ").append(d.getDay()).append(" 天");
                if (d.getTemplateName() != null && !d.getTemplateName().isBlank()) {
                    body.append(" · ").append(escape(d.getTemplateName()));
                }
                body.append("</div>");
                if (d.getActions() == null || d.getActions().isEmpty()) {
                    body.append("<div class=\"rest\">休息日</div>");
                } else {
                    body.append("<ul>");
                    for (PlanActionVO a : d.getActions()) {
                        body.append("<li>").append(escape(a.getName()))
                                .append("<span>").append(a.getTargetSets() == null ? 0 : a.getTargetSets())
                                .append(" 组</span></li>");
                    }
                    body.append("</ul>");
                }
                body.append("</div>");
            }
            body.append("</div>");
        }
        body.append(cardFoot("fitnote://share/plan/" + escape(code)));
        return page(vo.getName() + " · FitNote 计划分享", body.toString());
    }

    private String cardHead(String name, String author, String badge) {
        return "<div class=\"card\"><div class=\"title\">" + escape(name)
                + (badge == null ? "" : "<span class=\"badge\">" + escape(badge) + "</span>")
                + "</div>"
                + "<div class=\"author\">分享人：" + escape(author == null ? "匿名用户" : author) + "</div>";
    }

    private String cardFoot(String deepLink) {
        return "<a class=\"btn\" href=\"" + deepLink + "\">在 FitNote 中打开</a>"
                + "<a class=\"btn ghost\" href=\"" + escape(appDownloadUrl) + "\">下载 FitNote</a>"
                + "<p class=\"hint\">打开链接后可在 FitNote 内预览并一键导入；未安装可先下载。</p></div>";
    }

    private String errorPage(String message) {
        String msg = message == null ? "分享已失效" : message;
        return page("FitNote 分享", "<div class=\"card\"><div class=\"title\">" + escape(msg) + "</div>"
                + "<p class=\"hint\">对方可能已撤回该分享，或链接已失效。</p>"
                + "<a class=\"btn ghost\" href=\"" + escape(appDownloadUrl) + "\">下载 FitNote</a></div>");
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
                + ".title{font-size:22px;font-weight:700;display:flex;align-items:center;gap:8px;}"
                + ".badge{font-size:12px;font-weight:500;color:#378BFF;background:#eaf3ff;padding:2px 8px;border-radius:999px;}"
                + ".author{font-size:13px;color:#7a8499;margin-top:6px;}"
                + ".desc{font-size:14px;line-height:1.7;white-space:pre-wrap;margin:14px 0 6px;color:#3a4358;}"
                + ".stat{display:flex;gap:16px;font-size:13px;color:#5a657c;margin:10px 0 6px;}"
                + ".days{margin-top:12px;display:flex;flex-direction:column;gap:10px;}"
                + ".day{border:1px solid #eef1f6;border-radius:14px;padding:12px 14px;}"
                + ".day-title{font-size:14px;font-weight:600;margin-bottom:6px;}"
                + ".day ul{margin:0;padding-left:18px;font-size:13px;color:#3a4358;line-height:1.9;}"
                + ".day li span{color:#8a93a6;margin-left:8px;font-size:12px;}"
                + ".rest{font-size:13px;color:#9aa3b5;}"
                + ".btn{display:block;text-align:center;margin-top:14px;padding:13px 16px;border-radius:14px;"
                + "background:#378BFF;color:#fff;text-decoration:none;font-size:15px;font-weight:600;}"
                + ".btn.ghost{background:#eef3fb;color:#378BFF;}"
                + ".hint{font-size:12px;color:#9aa3b5;margin:12px 0 0;line-height:1.6;}"
                + "</style></head><body>" + body + "</body></html>";
    }

    private String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}