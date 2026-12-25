package com.fitnote.modules.plan.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fitnote.entity.SharedPlan;
import com.fitnote.mapper.SharedPlanMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PlanCountServiceImpl implements PlanCountService {

    private final SharedPlanMapper sharedPlanMapper;

    @Override
    public void incrView(Long id) {
        sharedPlanMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                .eq(SharedPlan::getId, id)
                .setSql("view_count = view_count + 1"));
    }

    @Override
    public void incrDownload(Long id) {
        sharedPlanMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                .eq(SharedPlan::getId, id)
                .setSql("download_count = download_count + 1"));
    }

    @Override
    public void incrCollect(Long id) {
        sharedPlanMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                .eq(SharedPlan::getId, id)
                .setSql("collect_count = collect_count + 1"));
    }

    @Override
    public void decrCollect(Long id) {
        sharedPlanMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                .eq(SharedPlan::getId, id)
                .setSql("collect_count = GREATEST(collect_count - 1, 0)"));
    }
}
