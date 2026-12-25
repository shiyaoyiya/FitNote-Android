package com.fitnote.modules.sharing;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/** 一次机审所需的全部输入：文本字段 + 发布者的事实统计数据（由调用方从各自表里取）。 */
@Data
@Builder(toBuilder = true)
public class ModerationInput {

    /** 需要检查的文本字段（如 名称 / 描述 / 动作名）。 */
    private List<Field> fields;

    /** 描述原文（用于近期相似度判断）。 */
    private String description;

    /** 是否申请公开（广场）。私密分享只做硬拦截检查。 */
    private boolean forPublic;

    /** 最近 24 小时内已公开提交数（用于发布频率限制）。 */
    private int recentPublicCount24h;

    /** 历史已公开分享总数（用于新号判断）。 */
    private int totalPublicCount;

    /** 最近 24 小时内同账号已公开分享的描述（用于相似度去重）。 */
    private List<String> recentDescriptions;

    /** 发布者注册时间（用于新号判断）。 */
    private LocalDateTime userRegisterTime;

    private LocalDateTime now;

    public record Field(String label, String text) {
    }
}