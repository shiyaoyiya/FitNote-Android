package com.fitnote.modules.plan.service;

import com.fitnote.common.PageVO;
import com.fitnote.modules.plan.dto.PlanPageQuery;
import com.fitnote.modules.plan.dto.PrivateSharePlanDTO;
import com.fitnote.modules.plan.dto.SharePlanDTO;
import com.fitnote.modules.plan.dto.UpdateSharePlanDTO;
import com.fitnote.modules.plan.vo.MyPlanVO;
import com.fitnote.modules.plan.vo.PlanSummaryVO;

import java.util.Map;

public interface PlanUserService {
    /** 提交分享单（旧版入口），返回 {id, shareCode, shareUrl}，状态 PENDING。 */
    Map<String, Object> share(SharePlanDTO dto, Long userId);

    /** 私密分享：跳过广场表单，同步机审通过后立即出码。 */
    Map<String, Object> sharePrivate(PrivateSharePlanDTO dto, Long userId);

    /** 申请上架广场：补齐展示信息并走机审（秒过即上架 / 存疑待审 / 硬拦截报错）。 */
    Map<String, Object> publish(Long id, UpdateSharePlanDTO dto, Long userId);

    /** 从广场撤回：visibility=0，链接保留。 */
    void unpublish(Long id, Long userId);

    /** 失效当前链接（原分享码停止解析）。 */
    void revoke(Long id, Long userId);

    /** 重新生成分享码（旧码作废）。 */
    Map<String, Object> regenerateLink(Long id, Long userId);

    PageVO<MyPlanVO> mine(Long userId, PlanPageQuery query);

    void update(Long id, UpdateSharePlanDTO dto, Long userId);

    void takeOffline(Long id, Long userId);

    void resubmit(Long id, Long userId);

    void collect(Long id, Long userId);

    void uncollect(Long id, Long userId);

    PageVO<PlanSummaryVO> collections(Long userId, PlanPageQuery query);
}
