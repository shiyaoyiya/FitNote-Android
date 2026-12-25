package com.fitnote.modules.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitnote.common.BusinessException;
import com.fitnote.common.PageVO;
import com.fitnote.common.ResultCode;
import com.fitnote.entity.BackupRecord;
import com.fitnote.entity.SharedTemplate;
import com.fitnote.entity.SysUser;
import com.fitnote.mapper.BackupRecordMapper;
import com.fitnote.mapper.SharedTemplateMapper;
import com.fitnote.mapper.SysUserMapper;
import com.fitnote.modules.backup.support.BackupStatsExtractResult;
import com.fitnote.modules.backup.support.BackupStatsExtractor;
import com.fitnote.modules.user.dto.UserQueryDTO;
import com.fitnote.modules.user.vo.BodyPartDistVO;
import com.fitnote.modules.user.vo.DailyVolumePointVO;
import com.fitnote.modules.user.vo.ShareTemplateMiniVO;
import com.fitnote.modules.user.vo.TemplateActionItemVO;
import com.fitnote.modules.user.vo.TrainingCalendarDayVO;
import com.fitnote.modules.user.vo.TrainingCalendarVO;
import com.fitnote.modules.user.vo.TrainingYearCalendarVO;
import com.fitnote.modules.user.vo.TrainingYearDayVO;
import com.fitnote.modules.user.vo.UserActionInfoVO;
import com.fitnote.modules.user.vo.UserDetailVO;
import com.fitnote.modules.user.vo.UserTemplateInfoVO;
import com.fitnote.modules.user.vo.UserTrainingStatsVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final SysUserMapper userMapper;
    private final BackupRecordMapper backupRecordMapper;
    private final SharedTemplateMapper sharedTemplateMapper;
    private final com.fitnote.support.BackupJsonCache backupJsonCache;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 全量重算时每个用户之间的休眠间隔（毫秒），避免打满磁盘 IO 拖慢在线请求 */
    @org.springframework.beans.factory.annotation.Value("${fitnote.stats.refresh-interval-ms:200}")
    private long refreshIntervalMs;

    @Override
    public PageVO<UserDetailVO> page(UserQueryDTO query) {
        int page = query.getPage() == null || query.getPage() < 1 ? 1 : query.getPage();
        int size = query.getSize() == null || query.getSize() < 1 ? 10 : query.getSize();

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            // 用户名即登录账号；邮箱仅做精确辅助检索（前端展示仍为脱敏串）
            wrapper.and(w -> w.like(SysUser::getUsername, kw)
                    .or().eq(SysUser::getEmail, kw));
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysUser::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(SysUser::getCreateTime);

        Page<SysUser> p = new Page<>(page, size);
        Page<SysUser> result = userMapper.selectPage(p, wrapper);

        List<UserDetailVO> records = result.getRecords().stream()
                .map(this::toVO)
                .collect(Collectors.toList());
        return new PageVO<>(result.getTotal(), records);
    }

    @Override
    public void ban(Long userId) {
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        u.setStatus(0);
        userMapper.updateById(u);
    }

    @Override
    public void unban(Long userId) {
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        u.setStatus(1);
        userMapper.updateById(u);
    }

    /**
     * 删除用户：SysUser.deleted 带 @TableLogic，deleteById 实际执行
     * UPDATE sys_user SET deleted=1 WHERE id=? AND deleted=0，
     * 因此账号从列表/登录中消失，但备份、模板等关联数据仍保留在库里，可随时恢复。
     */
    @Override
    public void deleteUser(Long userId) {
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        userMapper.deleteById(userId);
    }

    @Override
    public UserDetailVO detail(Long userId) {
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        return toVO(u);
    }

    @Override
    public long countTodayNew() {
        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();
        Long cnt = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .ge(SysUser::getRegisterTime, startOfDay));
        return cnt == null ? 0 : cnt;
    }

    private UserDetailVO toVO(SysUser u) {
        UserDetailVO vo = new UserDetailVO();
        vo.setId(u.getId());
        vo.setUsername(u.getUsername());
        vo.setAvatarUrl(u.getAvatarUrl());
        vo.setEmailMasked(com.fitnote.common.EmailUtils.mask(u.getEmail()));
        vo.setEmailBound(!com.fitnote.common.EmailUtils.isBlank(u.getEmail()));
        vo.setPhone(u.getPhone());
        vo.setGender(u.getGender());
        vo.setBirthday(u.getBirthday());
        vo.setStatus(u.getStatus());
        vo.setOpenid(u.getOpenid());
        vo.setLoginType(u.getLoginType());
        vo.setTotalTrainDays(u.getTotalTrainDays());
        vo.setTotalVolumeKg(u.getTotalVolumeKg());
        vo.setLastLoginTime(u.getLastLoginTime());
        vo.setLastActiveTime(u.getLastActiveTime());
        vo.setRegisterTime(u.getRegisterTime());
        return vo;
    }

    // --- 训练统计 ---

    @Override
    public int updateStatsGreatest(Long userId, Integer days, BigDecimal volumeKg) {
        if (userId == null) return 0;
        int d = days == null || days < 0 ? 0 : days;
        BigDecimal v = volumeKg == null ? BigDecimal.ZERO : volumeKg.setScale(2, java.math.RoundingMode.HALF_UP);
        return userMapper.updateTrainStatsGreatest(userId, d, v);
    }

    @Override
    public boolean refreshTrainStatsFromLatestBackup(Long userId) {
        if (userId == null) return false;
        BackupRecord latest = backupRecordMapper.selectOne(
                new LambdaQueryWrapper<BackupRecord>()
                        .eq(BackupRecord::getUserId, userId)
                        .orderByDesc(BackupRecord::getCreateTime)
                        .last("LIMIT 1"));
        if (latest == null) return false;

        // 方案 B 兼容：不再信任 BackupRecord 缓存的 totalDays/volumeKg，
        // 因为缓存可能是「按注册日期过滤」功能上线前写入的（含注册前历史数据）。
        // 始终从物理文件重新解析（携带 registerTime），保证正确性；低频异步调用，I/O 可接受。
        BackupStatsExtractResult stats = recalcBackupStatsByFile(latest);

        if (stats == null) return false;

        // 注意：这条分支是「基于最新备份文件的权威重算」，算出来的值就是对用户而言真实的累计训练数据
        // （registerTime 过滤之后 / 文件重新解析之后）。必须直接 SET 覆盖，不能走 GREATEST。
        // GREATEST 会让「值变小（比如方案 B 排除了注册前历史导致天数减少）」的正确更新被静默丢弃。
        SysUser patch = new SysUser();
        patch.setId(userId);
        patch.setTotalTrainDays(stats.getTotalDays());
        patch.setTotalVolumeKg(stats.getTotalVolumeKg());
        int affected = userMapper.updateById(patch);
        return affected > 0;
    }

    @Override
    public void refreshAllTrainStatsFromLatestBackup() {
        List<SysUser> users = userMapper.selectList(null);
        if (users == null || users.isEmpty()) return;
        int ok = 0;
        for (SysUser u : users) {
            try {
                if (Boolean.TRUE.equals(refreshTrainStatsFromLatestBackup(u.getId()))) ok++;
            } catch (Exception e) {
                log.warn("refresh user {} stats failed: {}", u.getId(), e.getMessage());
            }
            // 限速：每个用户之间休眠，避免「读盘 + 全量解析」把磁盘 IO 打满，
            // 进而拖慢同一时刻的管理端在线请求。
            if (refreshIntervalMs > 0) {
                try {
                    Thread.sleep(refreshIntervalMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    log.warn("refreshAll interrupted, stop early");
                    break;
                }
            }
        }
        log.info("refreshAllTrainStatsFromLatestBackup done, updated {}/{} users", ok, users.size());
    }

    /**
     * 读取备份物理文件，重新解析统计并写回 BackupRecord.totalDays/volumeKg。
     * 文件不存在 / 解析失败时不抛错，返回 null。
     * 解析结果走 BackupJsonCache，重复调用不再重复读盘。
     */
    private BackupStatsExtractResult recalcBackupStatsByFile(BackupRecord rec) {
        if (rec == null || !StringUtils.hasText(rec.getFilePath())) return null;
        try {
            Path p = Paths.get(rec.getFilePath());
            if (!Files.exists(p)) {
                log.debug("backup file not found, skip: {}", rec.getFilePath());
                return null;
            }
            JsonNode root = backupJsonCache.load(rec);
            if (root == null) return null;
            BackupStatsExtractResult r = BackupStatsExtractor.extract(root);
            // 写回备份记录（后续不用再读物理文件）。totalDays 为基本 int（>=0），>0 或 volumeKg 非空即写
            if (r.getTotalDays() > 0 || r.getTotalVolumeKg() != null) {
                BackupRecord patch = new BackupRecord();
                patch.setId(rec.getId());
                patch.setTotalDays(r.getTotalDays());
                patch.setTotalVolumeKg(r.getTotalVolumeKg());
                backupRecordMapper.updateById(patch);
            }
            return r;
        } catch (RuntimeException e) {
            log.warn("recalc backup {} stats failed: {}", rec.getId(), e.getMessage());
            return null;
        }
    }

    // ============================ 用户画像页：训练统计 ============================

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** 部位分布派生结果在 BackupJsonCache 中的命名空间（与备份预览等隔离） */
    private static final String CACHE_NS_BODY_PART = "user-body-part";

    /** 逐日训练明细（训练日历）的缓存命名空间，必须与其它派生结果区分，否则互相踩掉 */
    private static final String CACHE_NS_DAILY_TRAINING = "user-daily-training";

    /** 模板使用统计的缓存命名空间 */
    private static final String CACHE_NS_TEMPLATE_USAGE = "user-template-usage";

    /** 动作使用统计的缓存命名空间 */
    private static final String CACHE_NS_ACTION_USAGE = "user-action-usage";

    @Override
    public UserTrainingStatsVO getUserTrainingStats(Long userId) {
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");

        UserTrainingStatsVO vo = new UserTrainingStatsVO();
        vo.setTotalTrainDays(u.getTotalTrainDays() == null ? 0 : u.getTotalTrainDays());
        vo.setTotalVolumeKg(u.getTotalVolumeKg() == null ? BigDecimal.ZERO : u.getTotalVolumeKg());

        // 拉取该用户所有备份（按 createTime 升序）作为累计容量快照的数据来源
        List<BackupRecord> backups = backupRecordMapper.selectList(
                new LambdaQueryWrapper<BackupRecord>()
                        .eq(BackupRecord::getUserId, userId)
                        .select(BackupRecord::getId,
                                BackupRecord::getCreateTime,
                                BackupRecord::getTotalVolumeKg,
                                BackupRecord::getTotalDays,
                                BackupRecord::getTotalTemplates,
                                BackupRecord::getTotalActions,
                                // 曲线按日历累加需要读最新备份文件的逐日数据
                                BackupRecord::getFilePath)
                        .orderByAsc(BackupRecord::getCreateTime));

        int backupCount = backups == null ? 0 : backups.size();
        vo.setBackupCount(backupCount);

        // 近 30 天累计容量快照：用备份时间戳作为累计值的"上台阶"时刻
        List<DailyVolumePointVO> trend = buildDailyTrend(backups);
        vo.setDailyTrend(trend);

        // 4 大指标的 templates/actions 取最新备份（权威总天数/容量已在上面）
        if (backups != null && !backups.isEmpty()) {
            BackupRecord latest = backups.get(backups.size() - 1);
            vo.setTotalTemplates(latest.getTotalTemplates() == null ? 0 : latest.getTotalTemplates());
            vo.setTotalActions(latest.getTotalActions() == null ? 0 : latest.getTotalActions());
        } else {
            vo.setTotalTemplates(0);
            vo.setTotalActions(0);
        }

        // 部位容量分布：从最新备份文件解析（无文件时返回"暂无数据"）
        List<BodyPartDistVO> bodyDist = buildBodyPartDistribution(userId);
        vo.setBodyPartDist(bodyDist);

        return vo;
    }

    /**
     * 用户画像页 —— 训练日历。
     *
     * <p>为什么不用「近 30 天累计容量趋势」：容量是单调累加的，曲线必然一直向上，
     * 看不出任何行为差异；同样的数据按天铺成日历，能直接读出训练频率
     * （哪天练、哪天休息、连续练了几天、单日强度峰值）。</p>
     *
     * <p>数据来源是最新一份可读备份里的 {@code fitness_daydata}，
     * 整份解析结果按「备份文件签名」缓存，翻月份只做内存切片。</p>
     */
    @Override
    @SuppressWarnings("unchecked")
    public TrainingCalendarVO getUserTrainingCalendar(Long userId, Integer year, Integer month) {
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");

        YearMonth ym = resolveCalendarMonth(year, month);
        YearMonth now = YearMonth.now();
        int length = ym.lengthOfMonth();
        // 当月已过天数：未来月=0，当前月=今天几号，历史月=整月天数（出勤率的分母）
        int elapsedDays = ym.isAfter(now) ? 0
                : (ym.equals(now) ? LocalDate.now().getDayOfMonth() : length);

        TrainingCalendarVO vo = new TrainingCalendarVO();
        vo.setYear(ym.getYear());
        vo.setMonth(ym.getMonthValue());
        vo.setElapsedDays(elapsedDays);

        // 逐日明细：优先最新有物理文件的备份；无备份/解析失败 → 空表（日历全灰，不报错）
        Map<LocalDate, BackupStatsExtractor.DayTraining> daily = loadDailyTraining(userId);

        BigDecimal monthVolume = BigDecimal.ZERO;
        BigDecimal bestDayVolume = BigDecimal.ZERO;
        int trainedDays = 0;
        int restDays = 0;
        int streak = 0;
        int longestStreak = 0;
        List<TrainingCalendarDayVO> days = new ArrayList<>(length);
        for (int d = 1; d <= length; d++) {
            LocalDate date = ym.atDay(d);
            BackupStatsExtractor.DayTraining dt = daily.get(date);
            TrainingCalendarDayVO item = new TrainingCalendarDayVO();
            item.setDay(d);
            item.setDate(date.format(DATE_FMT));
            item.setTrained(dt != null && dt.trained);
            item.setRestDay(dt != null && dt.restDay);
            item.setRestReason(dt == null || dt.restReason == null ? "" : dt.restReason);
            item.setVolumeKg(dt == null || dt.volumeKg == null ? BigDecimal.ZERO : dt.volumeKg);
            item.setMinutes(dt == null ? 0 : dt.minutes);
            item.setActionCount(dt == null ? 0 : dt.actionCount);
            item.setSetCount(dt == null ? 0 : dt.setCount);
            item.setTemplates(dt == null ? Collections.emptyList() : dt.templates);
            days.add(item);

            if (item.isTrained()) {
                trainedDays++;
                streak++;
                if (streak > longestStreak) longestStreak = streak;
                monthVolume = monthVolume.add(item.getVolumeKg());
                if (item.getVolumeKg().compareTo(bestDayVolume) > 0) bestDayVolume = item.getVolumeKg();
            } else {
                // 休息日 / 空白日都会打断"连续训练"
                streak = 0;
            }
            if (item.isRestDay()) restDays++;
        }
        vo.setDays(days);
        vo.setTrainedDays(trainedDays);
        vo.setRestDays(restDays);
        vo.setMonthVolumeKg(monthVolume.setScale(2, RoundingMode.HALF_UP));
        vo.setBestDayVolumeKg(bestDayVolume.setScale(2, RoundingMode.HALF_UP));
        vo.setLongestStreak(longestStreak);
        return vo;
    }

    /**
     * 用户画像页 —— 年度训练日历（点「累计训练天数」卡片弹出）。
     *
     * <p>与月历共用同一份逐日明细，只是把窗口拉成一整年：每天只需要
     * "练了/休息/空白"，出勤率的分母是"该年已经过去的天数"。</p>
     */
    @Override
    public TrainingYearCalendarVO getUserTrainingYearCalendar(Long userId, Integer year) {
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");

        int y = year == null ? LocalDate.now().getYear() : year;
        LocalDate start = LocalDate.of(y, 1, 1);
        LocalDate end = start.withMonth(12).withDayOfMonth(31);
        LocalDate today = LocalDate.now();

        int elapsedDays;
        if (start.isAfter(today)) {
            elapsedDays = 0;                       // 未来年：出勤率无意义
        } else if (y == today.getYear()) {
            elapsedDays = today.getDayOfYear();    // 当前年：只算到今天
        } else {
            elapsedDays = end.getDayOfYear();      // 历史年：整年
        }

        Map<LocalDate, BackupStatsExtractor.DayTraining> daily = loadDailyTraining(userId);

        TrainingYearCalendarVO vo = new TrainingYearCalendarVO();
        vo.setYear(y);
        vo.setElapsedDays(elapsedDays);

        int trainedDays = 0;
        int restDays = 0;
        int streak = 0;
        int longestStreak = 0;
        BigDecimal yearVolume = BigDecimal.ZERO;
        List<TrainingYearDayVO> days = new ArrayList<>(end.getDayOfYear());
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            BackupStatsExtractor.DayTraining dt = daily.get(d);
            TrainingYearDayVO item = new TrainingYearDayVO();
            item.setDate(d.format(DATE_FMT));
            item.setTrained(dt != null && dt.trained);
            item.setRestDay(dt != null && dt.restDay);
            days.add(item);

            // 未来日期只铺格子、不进统计（否则出勤率和连续天数会被"还没到的日子"拉低）
            if (d.isAfter(today)) continue;
            if (item.isTrained()) {
                trainedDays++;
                streak++;
                if (streak > longestStreak) longestStreak = streak;
                if (dt != null && dt.volumeKg != null) yearVolume = yearVolume.add(dt.volumeKg);
            } else {
                streak = 0;
            }
            if (item.isRestDay()) restDays++;
        }
        vo.setDays(days);
        vo.setTrainedDays(trainedDays);
        vo.setRestDays(restDays);
        vo.setLongestStreak(longestStreak);
        vo.setTotalVolumeKg(yearVolume.setScale(2, RoundingMode.HALF_UP));
        return vo;
    }

    /**
     * 用户画像页 —— 模板信息（点「模板总数」卡片弹出）。
     * 模板库元信息 + 每个模板被练过多少天 / 练出多少容量 / 最近使用日期。
     */
    @Override
    @SuppressWarnings("unchecked")
    public List<UserTemplateInfoVO> getUserTrainingTemplates(Long userId) {
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");

        BackupRecord latest = findLatestBackupWithFile(userId);
        if (latest == null) return Collections.emptyList();
        String signature = backupJsonCache.signature(latest);
        List<BackupStatsExtractor.TemplateUsage> usage = backupJsonCache.getDerived(
                CACHE_NS_TEMPLATE_USAGE, signature, List.class, () -> computeTemplateUsage(latest));
        if (usage == null) return Collections.emptyList();

        List<UserTemplateInfoVO> out = new ArrayList<>(usage.size());
        for (BackupStatsExtractor.TemplateUsage t : usage) {
            UserTemplateInfoVO vo = new UserTemplateInfoVO();
            vo.setId(t.id);
            vo.setName(t.name);
            vo.setColor(t.color);
            vo.setActionCount(t.actionCount);
            vo.setTargetSets(t.targetSets);
            vo.setTrainedDays(t.trainedDays);
            vo.setTotalVolumeKg(t.totalVolumeKg);
            vo.setLastTrainedDate(t.lastTrainedDate == null ? "" : t.lastTrainedDate.format(DATE_FMT));
            List<TemplateActionItemVO> acts = new ArrayList<>(t.actions.size());
            for (BackupStatsExtractor.TemplateAction a : t.actions) {
                TemplateActionItemVO ai = new TemplateActionItemVO();
                ai.setOrder(a.order);
                ai.setName(a.name);
                ai.setSets(a.sets);
                ai.setCategoryName(a.categoryName == null ? "" : a.categoryName);
                acts.add(ai);
            }
            vo.setActions(acts);
            out.add(vo);
        }
        return out;
    }

    /**
     * 用户画像页 —— 动作信息（点「动作总数」卡片弹出）。
     * 动作库里的动作全量返回（没用过的也在），叠加容量 / 组数 / 使用天数 / 最近使用。
     */
    @Override
    @SuppressWarnings("unchecked")
    public List<UserActionInfoVO> getUserTrainingActions(Long userId) {
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");

        BackupRecord latest = findLatestBackupWithFile(userId);
        if (latest == null) return Collections.emptyList();
        String signature = backupJsonCache.signature(latest);
        List<BackupStatsExtractor.ActionUsage> usage = backupJsonCache.getDerived(
                CACHE_NS_ACTION_USAGE, signature, List.class, () -> computeActionUsage(latest));
        if (usage == null) return Collections.emptyList();

        List<UserActionInfoVO> out = new ArrayList<>(usage.size());
        for (BackupStatsExtractor.ActionUsage a : usage) {
            UserActionInfoVO vo = new UserActionInfoVO();
            vo.setName(a.name);
            vo.setCategoryName(a.categoryName == null ? "" : a.categoryName);
            vo.setTotalVolumeKg(a.totalVolumeKg);
            vo.setSetCount(a.setCount);
            vo.setUsageDays(a.usageDays);
            vo.setLastUsedDate(a.lastUsedDate == null ? "" : a.lastUsedDate.format(DATE_FMT));
            out.add(vo);
        }
        return out;
    }

    /** 取最新备份解析出的逐日训练明细（整份按文件签名缓存，按月/按年只做内存切片） */
    @SuppressWarnings("unchecked")
    private Map<LocalDate, BackupStatsExtractor.DayTraining> loadDailyTraining(Long userId) {
        BackupRecord latest = findLatestBackupWithFile(userId);
        if (latest == null) return Collections.emptyMap();
        String signature = backupJsonCache.signature(latest);
        Map<LocalDate, BackupStatsExtractor.DayTraining> cached = backupJsonCache.getDerived(
                CACHE_NS_DAILY_TRAINING, signature, Map.class, () -> computeDailyTraining(latest));
        return cached == null ? Collections.emptyMap() : cached;
    }

    /** 解析日历请求的月份：缺参或 month 越界时退回当前月，避免前端传错直接 500 */
    private YearMonth resolveCalendarMonth(Integer year, Integer month) {
        if (year == null || month == null || month < 1 || month > 12) return YearMonth.now();
        try {
            return YearMonth.of(year, month);
        } catch (Exception e) {
            return YearMonth.now();
        }
    }

    /** 最新一份「文件还在」的备份：备份记录可能指向已被清理的文件，逐个 stat 直到命中 */
    private BackupRecord findLatestBackupWithFile(Long userId) {
        List<BackupRecord> backups = backupRecordMapper.selectList(
                new LambdaQueryWrapper<BackupRecord>()
                        .eq(BackupRecord::getUserId, userId)
                        .select(BackupRecord::getId, BackupRecord::getFilePath, BackupRecord::getCreateTime)
                        .orderByDesc(BackupRecord::getCreateTime));
        if (backups == null) return null;
        for (BackupRecord b : backups) {
            if (b != null && backupJsonCache.signature(b) != null) return b;
        }
        return null;
    }

    /** 读备份 JSON 并解析全部逐日训练明细（结果由 backupJsonCache 按文件签名缓存） */
    private Map<LocalDate, BackupStatsExtractor.DayTraining> computeDailyTraining(BackupRecord record) {
        try {
            JsonNode root = backupJsonCache.load(record);
            if (root == null) return Collections.emptyMap();
            return BackupStatsExtractor.extractDailyTraining(root);
        } catch (RuntimeException e) {
            log.warn("load daily training from backup {} failed: {}", record.getId(), e.getMessage());
            return Collections.emptyMap();
        }
    }

    /** 读备份 JSON 并解析模板使用情况 */
    private List<BackupStatsExtractor.TemplateUsage> computeTemplateUsage(BackupRecord record) {
        try {
            JsonNode root = backupJsonCache.load(record);
            if (root == null) return Collections.emptyList();
            return BackupStatsExtractor.extractTemplateUsage(root);
        } catch (RuntimeException e) {
            log.warn("load template usage from backup {} failed: {}", record.getId(), e.getMessage());
            return Collections.emptyList();
        }
    }

    /** 读备份 JSON 并解析动作使用情况 */
    private List<BackupStatsExtractor.ActionUsage> computeActionUsage(BackupRecord record) {
        try {
            JsonNode root = backupJsonCache.load(record);
            if (root == null) return Collections.emptyList();
            return BackupStatsExtractor.extractActionUsage(root);
        } catch (RuntimeException e) {
            log.warn("load action usage from backup {} failed: {}", record.getId(), e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * 构造近 30 天「累计容量」曲线。
     *
     * <p>首选口径（2026-12-09 起）：从最新备份文件里的 fitness_daydata 逐日累加。
     * 用户可能把两年的历史数据一次性导入，备份记录的 createTime 全是导入当天；
     * 若拿 createTime 当锚点，曲线就会画成「导入当天从 0 跳到总量」。
     * 按日累加则能得到一条从 30 天前累计值起、逐日递增的正常曲线，
     * 且最后一天的值与用户总容量一致。</p>
     *
     * <p>兜底口径：备份文件缺失/解析失败时，退回原来的「备份快照台阶」逻辑，
     * 至少不会把曲线画成空的。</p>
     */
    private List<DailyVolumePointVO> buildDailyTrend(List<BackupRecord> backups) {
        LocalDate today = LocalDate.now();
        List<LocalDate> days = new ArrayList<>();
        for (int i = 29; i >= 0; i--) {
            days.add(today.minusDays(i));
        }

        Map<LocalDate, BigDecimal> dailyVolumes = loadDailyVolumesFromLatestBackup(backups);
        if (dailyVolumes != null && !dailyVolumes.isEmpty()) {
            return buildCumulativeTrend(days, dailyVolumes);
        }
        return buildSnapshotTrend(days, backups);
    }

    /** 读取最新（且有物理文件）备份的逐日容量；无文件/解析失败返回 null */
    private Map<LocalDate, BigDecimal> loadDailyVolumesFromLatestBackup(List<BackupRecord> backups) {
        if (backups == null || backups.isEmpty()) return null;
        for (int i = backups.size() - 1; i >= 0; i--) {
            BackupRecord b = backups.get(i);
            if (b == null || !StringUtils.hasText(b.getFilePath())) continue;
            try {
                JsonNode root = backupJsonCache.load(b);
                if (root == null) continue;
                return BackupStatsExtractor.extractDailyVolumes(root);
            } catch (RuntimeException e) {
                log.warn("load daily volumes from backup {} failed: {}", b.getId(), e.getMessage());
            }
        }
        return null;
    }

    /**
     * 逐日累加：曲线上的值是「截至当天的累计容量」。
     * 30 天窗口之前的历史会先累加成起点，所以第一天的值不是 0。
     */
    private List<DailyVolumePointVO> buildCumulativeTrend(List<LocalDate> days,
                                                         Map<LocalDate, BigDecimal> dailyVolumes) {
        LocalDate windowStart = days.get(0);
        BigDecimal carry = BigDecimal.ZERO;
        for (Map.Entry<LocalDate, BigDecimal> e : dailyVolumes.entrySet()) {
            if (!e.getKey().isBefore(windowStart)) break;
            carry = carry.add(e.getValue() == null ? BigDecimal.ZERO : e.getValue());
        }
        List<DailyVolumePointVO> points = new ArrayList<>(days.size());
        for (LocalDate d : days) {
            BigDecimal v = dailyVolumes.get(d);
            carry = carry.add(v == null ? BigDecimal.ZERO : v);
            points.add(new DailyVolumePointVO(d.format(DATE_FMT), carry.setScale(2, RoundingMode.HALF_UP)));
        }
        return points;
    }

    /**
     * 兜底：以用户备份的 createTime 作为"累计容量台阶"的锚点。
     * <ul>
     *   <li>某备份之前的所有天 → 容量的上一个台阶（无则为 0）</li>
     *   <li>从备份日到下一个备份日前一天 → 维持该备份的累计容量值</li>
     *   <li>最后一个备份日之后到今天 → 维持最后一个备份的累计容量值</li>
     * </ul>
     */
    private List<DailyVolumePointVO> buildSnapshotTrend(List<LocalDate> days, List<BackupRecord> backups) {
        // 把备份按日期分组（同一天多次备份取最后一次的累计值）
        Map<LocalDate, BigDecimal> dayToVolume = new LinkedHashMap<>();
        if (backups != null) {
            for (BackupRecord b : backups) {
                if (b.getCreateTime() == null) continue;
                LocalDate d = b.getCreateTime().toLocalDate();
                BigDecimal v = b.getTotalVolumeKg() == null ? BigDecimal.ZERO : b.getTotalVolumeKg();
                dayToVolume.put(d, v);
            }
        }

        // 把备份的日期-值键值对按日期升序
        List<Map.Entry<LocalDate, BigDecimal>> sorted = dayToVolume.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .collect(Collectors.toList());

        List<DailyVolumePointVO> points = new ArrayList<>();
        BigDecimal carry = BigDecimal.ZERO;
        int idx = 0;
        for (LocalDate d : days) {
            // 把所有 <= d 的备份值滚动到 carry
            while (idx < sorted.size() && !sorted.get(idx).getKey().isAfter(d)) {
                carry = sorted.get(idx).getValue();
                idx++;
            }
            points.add(new DailyVolumePointVO(d.format(DATE_FMT), carry.setScale(2, RoundingMode.HALF_UP)));
        }
        return points;
    }

    /**
     * 从最新备份 JSON 解析训练动作的部位分布。
     * 优先从 fitness_actions 的 categories 字段获取动作分类，
     * 匹配不到时回退到关键字匹配。无备份或解析失败 → 返回占位。
     */
    private List<BodyPartDistVO> buildBodyPartDistribution(Long userId) {
        BackupRecord latest = backupRecordMapper.selectOne(
                new LambdaQueryWrapper<BackupRecord>()
                        .eq(BackupRecord::getUserId, userId)
                        .orderByDesc(BackupRecord::getCreateTime)
                        .last("LIMIT 1"));
        if (latest == null || !StringUtils.hasText(latest.getFilePath())) {
            return Collections.singletonList(new BodyPartDistVO("暂无数据", BigDecimal.ZERO));
        }
        // 解析结果按「备份ID + 文件mtime + 文件长度」缓存：同一份备份重复打开画像页直接命中。
        // namespace 必须与备份预览区分开，否则两者共用 key 会互相踩掉（预览弹窗数据变 0）。
        String signature = backupJsonCache.signature(latest);
        @SuppressWarnings("unchecked")
        List<BodyPartDistVO> cached = backupJsonCache.getDerived(CACHE_NS_BODY_PART, signature, List.class,
                () -> computeBodyPartDistribution(latest));
        if (cached == null || cached.isEmpty()) {
            return Collections.singletonList(new BodyPartDistVO("暂无数据", BigDecimal.ZERO));
        }
        return cached;
    }

    @SuppressWarnings("unchecked")
    private List<BodyPartDistVO> computeBodyPartDistribution(BackupRecord latest) {
        try {
            JsonNode root = backupJsonCache.load(latest);
            if (root == null) {
                return Collections.singletonList(new BodyPartDistVO("暂无数据", BigDecimal.ZERO));
            }
            JsonNode data = root.path("data");
            JsonNode daydata = data.path("fitness_daydata");
            if (!daydata.isObject()) {
                return Collections.singletonList(new BodyPartDistVO("暂无数据", BigDecimal.ZERO));
            }

            // 从 fitness_actions 构建 动作名 → 部位 映射表
            Map<String, String> actionPartMap = new HashMap<>();
            JsonNode actions = data.path("fitness_actions");
            if (actions != null && actions.isArray()) {
                for (JsonNode act : actions) {
                    String name = act.has("name") ? act.get("name").asText() : "";
                    if (name.isEmpty()) continue;
                    JsonNode cats = act.get("categories");
                    if (cats != null && cats.isArray() && cats.size() > 0) {
                        String part = categoryToPart(cats.get(0).asText());
                        if (part != null) actionPartMap.put(name, part);
                    }
                }
            }

            // 部位 → 累计容量
            Map<String, BigDecimal> acc = new LinkedHashMap<>();
            acc.put("胸", BigDecimal.ZERO);
            acc.put("背", BigDecimal.ZERO);
            acc.put("腿", BigDecimal.ZERO);
            acc.put("肩", BigDecimal.ZERO);
            acc.put("臂", BigDecimal.ZERO);
            acc.put("核心", BigDecimal.ZERO);
            acc.put("其他", BigDecimal.ZERO);

            Iterator<Map.Entry<String, JsonNode>> days = daydata.fields();
            while (days.hasNext()) {
                JsonNode dayNode = days.next().getValue();
                if (dayNode == null || !dayNode.isObject()) continue;
                JsonNode entries = dayNode.get("entries");
                if (entries == null || !entries.isObject()) continue;
                Iterator<Map.Entry<String, JsonNode>> es = entries.fields();
                while (es.hasNext()) {
                    Map.Entry<String, JsonNode> e = es.next();
                    String actionName = e.getKey();
                    JsonNode entryNode = e.getValue();
                    BigDecimal vol;
                    if (entryNode != null && entryNode.isArray()) {
                        vol = BigDecimal.ZERO;
                        for (JsonNode item : entryNode) vol = vol.add(sumEntryVolume(item));
                    } else {
                        vol = sumEntryVolume(entryNode);
                    }
                    if (vol.compareTo(BigDecimal.ZERO) == 0) continue;
                    String part = actionPartMap.getOrDefault(actionName, classifyBodyPart(actionName));
                    acc.merge(part, vol, BigDecimal::add);
                }
            }

            // 过滤掉 0 的部位，按容量降序
            List<BodyPartDistVO> list = acc.entrySet().stream()
                    .filter(en -> en.getValue().compareTo(BigDecimal.ZERO) > 0)
                    .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                    .map(en -> new BodyPartDistVO(en.getKey(), en.getValue().setScale(2, RoundingMode.HALF_UP)))
                    .collect(Collectors.toList());
            if (list.isEmpty()) {
                return Collections.singletonList(new BodyPartDistVO("暂无数据", BigDecimal.ZERO));
            }
            return list;
        } catch (Exception ex) {
            log.warn("computeBodyPartDistribution backup {} failed: {}", latest.getId(), ex.getMessage());
            return Collections.singletonList(new BodyPartDistVO("暂无数据", BigDecimal.ZERO));
        }
    }

    /** fitness_actions 的英文分类 ID → 中文部位名 */
    private String categoryToPart(String category) {
        if (category == null) return null;
        switch (category) {
            case "chest": return "胸";
            case "back": return "背";
            case "legs": return "腿";
            case "shoulders": return "肩";
            case "arms": return "臂";
            case "abs": return "核心";
            default: return null;
        }
    }

    /**
     * 动作名 → 部位。关键字匹配，未命中归「其他」。
     * 用英文小写比较，兼顾中英文动作名。
     */
    private String classifyBodyPart(String actionName) {
        if (!StringUtils.hasText(actionName)) return "其他";
        String n = actionName.toLowerCase(Locale.ROOT);
        if (containsAny(n, "胸", "chest", "bench", "卧推", "推胸", "夹胸", "飞鸟", "平推", "push-up", "pushup")) return "胸";
        if (containsAny(n, "背", "back", "row", "pull", "dead", "硬拉", "引体", "高位", "划船", "下拉", "面拉", "直臂下压", "山羊挺身")) return "背";
        if (containsAny(n, "腿", "leg", "squat", "lunge", "深蹲", "箭步", "倒蹬", "臀推", "蹲", "髋内收")) return "腿";
        if (containsAny(n, "肩", "shoulder", "press", "侧平举", "前平举", "推举", "推肩", "平举", "提拉", "耸肩")) return "肩";
        if (containsAny(n, "臂", "bicep", "tricep", "curl", "弯举", "臂屈伸", "下压", "窄推")) return "臂";
        if (containsAny(n, "腹", "核心", "core", "crunch", "plank", "平板", "卷腹", "举腿")) return "核心";
        return "其他";
    }

    private boolean containsAny(String text, String... keys) {
        for (String k : keys) if (text.contains(k)) return true;
        return false;
    }

    /** 复用 BackupStatsExtractor 的单 entry 容量算法（这里不直接调私有方法，复刻一份最小集合） */
    private BigDecimal sumEntryVolume(JsonNode entry) {
        if (entry == null || entry.isNull()) return BigDecimal.ZERO;
        BigDecimal s = BigDecimal.ZERO;
        JsonNode stages = entry.get("stages");
        if (stages != null && stages.isArray()) {
            for (JsonNode st : stages) s = s.add(stageVol(st));
            if (s.compareTo(BigDecimal.ZERO) != 0) return s;
        }
        BigDecimal t = toBD(entry.get("total"));
        if (t.compareTo(BigDecimal.ZERO) != 0) return t;
        JsonNode input = entry.get("input");
        if (input != null && input.isTextual()) {
            BigDecimal v = parseInput(input.asText());
            if (v.compareTo(BigDecimal.ZERO) != 0) return v;
        }
        return BigDecimal.ZERO;
    }

    /**
     * 单 stage 容量口径需与 BackupStatsExtractor 保持一致：volumeLoad > total > weight*reps。
     * total 已含小程序端单侧动作的 ×2 倍数，用 weight*reps 重算会让哑铃类动作少一半。
     */
    private BigDecimal stageVol(JsonNode st) {
        if (st == null || st.isNull()) return BigDecimal.ZERO;
        BigDecimal vl = toBD(st.get("volumeLoad"));
        if (vl.compareTo(BigDecimal.ZERO) != 0) return vl;
        BigDecimal t = toBD(st.get("total"));
        if (t.compareTo(BigDecimal.ZERO) != 0) return t;
        BigDecimal w = toBD(st.get("weight"));
        BigDecimal r = toBD(st.get("reps"));
        return w.multiply(r);
    }

    private BigDecimal toBD(JsonNode n) {
        if (n == null || n.isNull() || n.isMissingNode()) return BigDecimal.ZERO;
        try {
            return new BigDecimal(n.asText()).setScale(2, RoundingMode.HALF_UP);
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private BigDecimal parseInput(String text) {
        if (text == null) return BigDecimal.ZERO;
        String[] parts = text.trim().split("\\s*[×xX*]\\s*");
        if (parts.length != 2) return BigDecimal.ZERO;
        try {
            return new BigDecimal(parts[0].trim()).multiply(new BigDecimal(parts[1].trim()));
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    // ============================ 用户画像页：分享模板列表 ============================

    @Override
    public PageVO<ShareTemplateMiniVO> pageUserShareTemplates(Long userId, Integer page, Integer size) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 5 : size;

        Page<SharedTemplate> pg = new Page<>(p, s);
        Page<SharedTemplate> result = sharedTemplateMapper.selectPage(pg,
                new LambdaQueryWrapper<SharedTemplate>()
                        .eq(SharedTemplate::getUserId, userId)
                        .select(SharedTemplate.class, t -> !"template_data".equals(t.getColumn()))
                        .orderByDesc(SharedTemplate::getCreateTime));

        List<ShareTemplateMiniVO> records = result.getRecords().stream()
                .map(this::toShareMiniVO)
                .collect(Collectors.toList());
        return new PageVO<>(result.getTotal(), records);
    }

    private ShareTemplateMiniVO toShareMiniVO(SharedTemplate st) {
        ShareTemplateMiniVO vo = new ShareTemplateMiniVO();
        vo.setId(st.getId());
        vo.setName(st.getName());
        vo.setDescription(st.getDescription());
        vo.setCoverColor(st.getCoverColor());
        vo.setActionCount(st.getActionCount());
        vo.setTotalSets(st.getTotalSets());
        vo.setStatus(st.getStatus());
        vo.setRejectReason(st.getRejectReason());
        vo.setViewCount(st.getViewCount() == null ? 0 : st.getViewCount());
        vo.setCollectCount(st.getCollectCount() == null ? 0 : st.getCollectCount());
        vo.setDownloadCount(st.getDownloadCount() == null ? 0 : st.getDownloadCount());
        vo.setCreateTime(st.getCreateTime());
        return vo;
    }
}
