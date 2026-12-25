package com.fitnote.modules.sharing.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fitnote.common.BusinessException;
import com.fitnote.common.PageVO;
import com.fitnote.common.ResultCode;
import com.fitnote.entity.ModerationTerm;
import com.fitnote.mapper.ModerationTermMapper;
import com.fitnote.modules.sharing.ModerationDecision;
import com.fitnote.modules.sharing.ModerationInput;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ModerationServiceImpl implements ModerationService {

    public static final int PUBLIC_LIMIT_PER_DAY = 5;
    public static final int NEW_ACCOUNT_DAYS = 7;
    public static final int NEW_ACCOUNT_MIN_SHARES = 3;
    public static final double SIMILARITY_THRESHOLD = 0.8;

    private static final Pattern PHONE = Pattern.compile("(?<!\\d)1[3-9]\\d{9}(?!\\d)");
    private static final Pattern URL = Pattern.compile("(?i)(https?://|www\\.)\\S+");
    private static final Pattern EMAIL = Pattern.compile("(?i)[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}");
    private static final Pattern CONTACT = Pattern.compile(
            "(?i)(微信号?|vx|v信|wx|qq|扣扣|群号|加群)\\s*[:：]?\\s*[a-z0-9_-]{5,}");
    private static final Pattern QQ_NUMBER = Pattern.compile("(?i)q{2}\\s*[:：]?\\s*\\d{5,}");

    private final ModerationTermMapper termMapper;

    @Override
    public ModerationDecision evaluate(ModerationInput input) {
        if (input == null) return ModerationDecision.pass();
        List<ModerationInput.Field> fields = new ArrayList<>();
        if (input.getFields() != null) {
            for (ModerationInput.Field f : input.getFields()) {
                if (f != null && StringUtils.hasText(f.text())) fields.add(f);
            }
        }

        // 1) 硬性内置规则：联系方式与外链
        for (ModerationInput.Field f : fields) {
            String hit = builtinContactHit(f.text());
            if (hit != null) {
                return ModerationDecision.block("「" + f.label() + "」包含" + hit + "，请修改后再试");
            }
        }

        // 2) 词表：block 直接拦，warn 待会决定是否转人工
        List<ModerationTerm> terms = loadEnabledTerms();
        for (ModerationTerm term : terms) {
            if (!"block".equals(term.getLevel())) continue;
            for (ModerationInput.Field f : fields) {
                if (containsIgnoreCase(f.text(), term.getWord())) {
                    return ModerationDecision.block("「" + f.label() + "」包含违规词：" + term.getWord());
                }
            }
        }

        if (!input.isForPublic()) {
            return ModerationDecision.pass();
        }

        // 3) 发布频率：同一账号 24 小时内最多 5 条公开
        if (input.getRecentPublicCount24h() >= PUBLIC_LIMIT_PER_DAY) {
            return ModerationDecision.block("24 小时内公开分享已达 " + PUBLIC_LIMIT_PER_DAY + " 条上限，请明天再试");
        }

        // 4) 弱疑词 → 转人工
        for (ModerationTerm term : terms) {
            if (!"warn".equals(term.getLevel())) continue;
            for (ModerationInput.Field f : fields) {
                if (containsIgnoreCase(f.text(), term.getWord())) {
                    return ModerationDecision.manual("包含疑似营销词「" + term.getWord() + "」，已转人工审核");
                }
            }
        }

        // 5) 近期同账号内容高度相似 → 转人工
        if (StringUtils.hasText(input.getDescription()) && input.getRecentDescriptions() != null) {
            for (String recent : input.getRecentDescriptions()) {
                if (similarity(recent, input.getDescription()) > SIMILARITY_THRESHOLD) {
                    return ModerationDecision.manual("近期有内容高度相似的分享，已转人工审核");
                }
            }
        }

        // 6) 新号：注册不满 7 天，或历史公开不足 3 条
        LocalDateTime now = input.getNow() == null ? LocalDateTime.now() : input.getNow();
        if (input.getUserRegisterTime() != null
                && input.getUserRegisterTime().isAfter(now.minusDays(NEW_ACCOUNT_DAYS))) {
            return ModerationDecision.manual("新账号首次发布公开内容，需人工审核");
        }
        if (input.getTotalPublicCount() < NEW_ACCOUNT_MIN_SHARES) {
            return ModerationDecision.manual("历史公开分享不足 " + NEW_ACCOUNT_MIN_SHARES + " 条，首次公开需人工审核");
        }

        return ModerationDecision.pass();
    }

    @Override
    public double similarity(String a, String b) {
        Set<String> sa = bigrams(a);
        Set<String> sb = bigrams(b);
        if (sa.isEmpty() || sb.isEmpty()) return 0d;
        Set<String> inter = new HashSet<>(sa);
        inter.retainAll(sb);
        Set<String> union = new HashSet<>(sa);
        union.addAll(sb);
        return (double) inter.size() / union.size();
    }

    @Override
    public PageVO<ModerationTerm> pageTerms(int page, int size, String keyword, String level) {
        int p = Math.max(page, 1);
        int s = size < 1 ? 10 : Math.min(size, 100);
        LambdaQueryWrapper<ModerationTerm> w = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) w.like(ModerationTerm::getWord, keyword.trim());
        if (StringUtils.hasText(level)) w.eq(ModerationTerm::getLevel, level.trim());
        w.orderByDesc(ModerationTerm::getId);
        Page<ModerationTerm> result = termMapper.selectPage(new Page<>(p, s), w);
        return new PageVO<>(result.getTotal(), result.getRecords());
    }

    @Override
    public ModerationTerm saveTerm(Long id, String word, String level, String category, Integer enabled) {
        String w = word == null ? "" : word.trim();
        if (w.isEmpty()) throw new BusinessException(ResultCode.BAD_REQUEST, "词条不能为空");
        if (w.length() > 64) throw new BusinessException(ResultCode.BAD_REQUEST, "词条不超过 64 字");
        if (!"block".equals(level) && !"warn".equals(level)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "级别必须为 block 或 warn");
        }
        String cat = StringUtils.hasText(category) ? category.trim() : "通用";
        int en = enabled == null || enabled != 0 ? 1 : 0;

        LambdaQueryWrapper<ModerationTerm> dup = new LambdaQueryWrapper<ModerationTerm>()
                .eq(ModerationTerm::getWord, w)
                .eq(ModerationTerm::getLevel, level);
        if (id != null) dup.ne(ModerationTerm::getId, id);
        Long cnt = termMapper.selectCount(dup);
        if (cnt != null && cnt > 0) {
            throw new BusinessException(ResultCode.CONFLICT, "该级别下已存在相同词条");
        }

        ModerationTerm term = new ModerationTerm();
        term.setWord(w);
        term.setLevel(level);
        term.setCategory(cat);
        term.setEnabled(en);
        if (id != null) {
            ModerationTerm exists = termMapper.selectById(id);
            if (exists == null) throw new BusinessException(ResultCode.NOT_FOUND, "词条不存在");
            term.setId(id);
            termMapper.updateById(term);
        } else {
            termMapper.insert(term);
        }
        return term;
    }

    @Override
    public void deleteTerm(Long id) {
        if (id == null) return;
        termMapper.deleteById(id);
    }

    private List<ModerationTerm> loadEnabledTerms() {
        List<ModerationTerm> list = termMapper.selectList(
                new LambdaQueryWrapper<ModerationTerm>().eq(ModerationTerm::getEnabled, 1));
        return list == null ? Collections.emptyList() : list;
    }

    private String builtinContactHit(String text) {
        if (PHONE.matcher(text).find()) return "手机号";
        if (URL.matcher(text).find()) return "外链";
        if (EMAIL.matcher(text).find()) return "邮箱";
        if (CONTACT.matcher(text).find() || QQ_NUMBER.matcher(text).find()) return "联系方式";
        return null;
    }

    private boolean containsIgnoreCase(String text, String word) {
        if (!StringUtils.hasText(text) || !StringUtils.hasText(word)) return false;
        return text.toLowerCase(Locale.ROOT).contains(word.toLowerCase(Locale.ROOT));
    }

    private Set<String> bigrams(String raw) {
        if (!StringUtils.hasText(raw)) return Collections.emptySet();
        String cleaned = raw.toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{Punct}，。！？、；：“”‘’（）【】《》]+", "");
        if (cleaned.length() < 2) return cleaned.isEmpty() ? Collections.emptySet() : Set.of(cleaned);
        Set<String> set = new HashSet<>();
        for (int i = 0; i < cleaned.length() - 1; i++) {
            set.add(cleaned.substring(i, i + 2));
        }
        return set;
    }
}