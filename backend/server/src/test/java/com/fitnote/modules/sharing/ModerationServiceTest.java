package com.fitnote.modules.sharing;

import com.fitnote.entity.ModerationTerm;
import com.fitnote.mapper.ModerationTermMapper;
import com.fitnote.modules.sharing.service.ModerationServiceImpl;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ModerationServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 26, 20, 0);

    private ModerationServiceImpl serviceWithTerms(ModerationTerm... terms) {
        ModerationTermMapper mapper = mock(ModerationTermMapper.class);
        when(mapper.selectList(any())).thenReturn(List.of(terms));
        return new ModerationServiceImpl(mapper);
    }

    private ModerationTerm term(String word, String level) {
        ModerationTerm t = new ModerationTerm();
        t.setWord(word);
        t.setLevel(level);
        t.setEnabled(1);
        return t;
    }

    private ModerationInput.ModerationInputBuilder publicInput(String name, String description) {
        return ModerationInput.builder()
                .fields(List.of(new ModerationInput.Field("名称", name), new ModerationInput.Field("描述", description)))
                .description(description)
                .forPublic(true)
                .recentPublicCount24h(0)
                .totalPublicCount(10)
                .recentDescriptions(Collections.emptyList())
                .userRegisterTime(NOW.minusDays(100))
                .now(NOW);
    }

    @Test
    void phoneNumberInDescriptionIsHardBlocked() {
        ModerationDecision d = serviceWithTerms()
                .evaluate(publicInput("腿上肢", "有事打 13812345678").build());
        assertEquals(ModerationDecision.Action.BLOCK, d.getAction());
        assertTrue(d.getMessage().contains("描述"));
        assertTrue(d.getMessage().contains("手机号"));
    }

    @Test
    void externalLinkIsHardBlocked() {
        ModerationDecision d = serviceWithTerms()
                .evaluate(publicInput("推日", "见 https://example.com/x").build());
        assertEquals(ModerationDecision.Action.BLOCK, d.getAction());
        assertTrue(d.getMessage().contains("外链"));
    }

    @Test
    void wechatContactIsHardBlockedEvenInPrivateShare() {
        ModerationDecision d = serviceWithTerms()
                .evaluate(publicInput("推日", "加我微信 abc12345").build().toBuilder().forPublic(false).build());
        assertEquals(ModerationDecision.Action.BLOCK, d.getAction());
    }

    @Test
    void blockLevelTermBlocksPublicAndPrivate() {
        ModerationDecision d = serviceWithTerms(term("代练", "block"))
                .evaluate(publicInput("推日", "专业代练").build().toBuilder().forPublic(false).build());
        assertEquals(ModerationDecision.Action.BLOCK, d.getAction());
        assertTrue(d.getMessage().contains("代练"));
    }

    @Test
    void warnLevelTermSendsPublicSubmissionToManualReview() {
        ModerationDecision d = serviceWithTerms(term("私教", "warn"))
                .evaluate(publicInput("推日", "私教推荐的推日").build());
        assertEquals(ModerationDecision.Action.MANUAL, d.getAction());
        assertTrue(d.getMessage().contains("私教"));
    }

    @Test
    void privateShareIgnoresWarnTermsAndNewAccountThresholds() {
        ModerationInput input = publicInput("推日", "私教推荐的推日").build().toBuilder()
                .forPublic(false)
                .userRegisterTime(NOW.minusHours(1))
                .totalPublicCount(0)
                .build();
        ModerationDecision d = serviceWithTerms(term("私教", "warn")).evaluate(input);
        assertEquals(ModerationDecision.Action.PASS, d.getAction());
    }

    @Test
    void sixthPublicSubmissionWithin24HoursIsBlocked() {
        ModerationDecision d = serviceWithTerms()
                .evaluate(publicInput("推日", "干净描述").build().toBuilder()
                        .recentPublicCount24h(5).build());
        assertEquals(ModerationDecision.Action.BLOCK, d.getAction());
        assertTrue(d.getMessage().contains("上限"));
    }

    @Test
    void brandNewAccountGoesToManualReview() {
        ModerationDecision d = serviceWithTerms()
                .evaluate(publicInput("推日", "干净描述").build().toBuilder()
                        .userRegisterTime(NOW.minusDays(2)).build());
        assertEquals(ModerationDecision.Action.MANUAL, d.getAction());
    }

    @Test
    void accountWithFewerThanThreePublicSharesGoesToManualReview() {
        ModerationDecision d = serviceWithTerms()
                .evaluate(publicInput("推日", "干净描述").build().toBuilder()
                        .totalPublicCount(2).build());
        assertEquals(ModerationDecision.Action.MANUAL, d.getAction());
    }

    @Test
    void similarRecentDescriptionGoesToManualReview() {
        ModerationDecision d = serviceWithTerms()
                .evaluate(publicInput("推日", "胸肩三头循环，周一卧推周三上斜推").build().toBuilder()
                        .recentDescriptions(List.of("胸肩三头循环，周一卧推周三上斜推！")).build());
        assertEquals(ModerationDecision.Action.MANUAL, d.getAction());
        assertTrue(d.getMessage().contains("相似"));
    }

    @Test
    void cleanSubmissionFromEstablishedAccountPasses() {
        ModerationDecision d = serviceWithTerms(term("代练", "block"), term("私教", "warn"))
                .evaluate(publicInput("推日", "适合新手的胸肩训练").build());
        assertEquals(ModerationDecision.Action.PASS, d.getAction());
    }

    @Test
    void similarityIsZeroForUnrelatedText() {
        ModerationServiceImpl service = serviceWithTerms();
        assertTrue(service.similarity("胸肩训练计划", "腿部硬拉日") < 0.2);
        assertTrue(service.similarity("胸肩训练计划", "胸肩训练计划") > 0.99);
    }
}