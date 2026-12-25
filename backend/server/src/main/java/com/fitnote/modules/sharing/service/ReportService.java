package com.fitnote.modules.sharing.service;

import com.fitnote.common.PageVO;
import com.fitnote.modules.sharing.vo.ReportItemVO;

public interface ReportService {

    /** 用户举报一条当前可见的分享（公开已上架或私链可解析）。满足阈值时自动隐藏待复核。 */
    void submit(String targetType, Long targetId, Integer reason, String detail, Long userId);

    /** 管理端举报列表（每条举报一行，可按处理状态 / 目标类型筛选）。 */
    PageVO<ReportItemVO> page(Integer status, String targetType, int page, int size);

    /** 管理端处置：action 1 = 确认违规下架，2 = 不违规恢复。按目标内容整体裁定。 */
    void handle(String targetType, Long targetId, Integer action, Long adminId);
}