package com.fitnote.modules.sharing.service;

import com.fitnote.common.PageVO;
import com.fitnote.entity.ModerationTerm;
import com.fitnote.modules.sharing.ModerationDecision;
import com.fitnote.modules.sharing.ModerationInput;

public interface ModerationService {

    /**
     * 机审：硬拦截（违禁词 / 联系方式与外链 / 强引流词 / 发布频率超限）→ BLOCK；
     * 转人工（弱疑词 / 新号 / 近期高度相似）→ MANUAL；其余 PASS。
     * 私密分享（forPublic = false）只做硬拦截检查。
     */
    ModerationDecision evaluate(ModerationInput input);

    /** 描述相似度（字符二元组 Jaccard），0..1。 */
    double similarity(String a, String b);

    PageVO<ModerationTerm> pageTerms(int page, int size, String keyword, String level);

    ModerationTerm saveTerm(Long id, String word, String level, String category, Integer enabled);

    void deleteTerm(Long id);
}