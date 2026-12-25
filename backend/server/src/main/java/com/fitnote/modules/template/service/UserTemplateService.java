package com.fitnote.modules.template.service;

import com.fitnote.common.PageVO;
import com.fitnote.modules.template.dto.PrivateShareTemplateDTO;
import com.fitnote.modules.template.dto.ShareTemplateDTO;
import com.fitnote.modules.template.dto.SquarePageQuery;
import com.fitnote.modules.template.dto.UpdateShareTemplateDTO;
import com.fitnote.modules.template.vo.MyTemplateVO;
import com.fitnote.modules.template.vo.SquareTemplateVO;

import java.util.Map;

public interface UserTemplateService {
    Long share(ShareTemplateDTO dto, Long userId);

    /** 私密分享：跳过广场表单，同步机审通过后立即出码，返回 {id, shareCode, shareUrl, visibility, status}。 */
    Map<String, Object> sharePrivate(PrivateShareTemplateDTO dto, Long userId);

    /** 申请上架广场：补齐展示信息并走机审（秒过即上架 / 存疑待审 / 硬拦截报错）。 */
    Map<String, Object> publish(Long id, UpdateShareTemplateDTO dto, Long userId);

    /** 从广场撤回：visibility=0，链接保留。 */
    void unpublish(Long id, Long userId);

    /** 失效当前链接（原分享码停止解析）。 */
    void revoke(Long id, Long userId);

    /** 重新生成分享码（旧码作废）。 */
    Map<String, Object> regenerateLink(Long id, Long userId);

    void update(Long id, UpdateShareTemplateDTO dto, Long userId);

    void takeOffline(Long id, Long userId);

    void resubmit(Long id, Long userId);

    void collect(Long id, Long userId);

    void uncollect(Long id, Long userId);

    PageVO<MyTemplateVO> mine(Long userId, SquarePageQuery query);

    PageVO<SquareTemplateVO> collections(Long userId, SquarePageQuery query);
}
