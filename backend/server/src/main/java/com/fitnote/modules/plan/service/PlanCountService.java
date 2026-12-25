package com.fitnote.modules.plan.service;

/** 计划计数服务：浏览/下载/收藏计数的原子自增自减。 */
public interface PlanCountService {
    void incrView(Long id);

    void incrDownload(Long id);

    void incrCollect(Long id);

    void decrCollect(Long id);
}
