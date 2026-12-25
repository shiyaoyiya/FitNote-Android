package com.fitnote.modules.sharing;

/** 机审三档结果：秒过 / 转人工 / 硬拦截。 */
public class ModerationDecision {

    public enum Action {
        PASS,
        MANUAL,
        BLOCK
    }

    private final Action action;
    private final String message;

    private ModerationDecision(Action action, String message) {
        this.action = action;
        this.message = message;
    }

    public static ModerationDecision pass() {
        return new ModerationDecision(Action.PASS, null);
    }

    public static ModerationDecision manual(String message) {
        return new ModerationDecision(Action.MANUAL, message);
    }

    public static ModerationDecision block(String message) {
        return new ModerationDecision(Action.BLOCK, message);
    }

    public Action getAction() {
        return action;
    }

    public String getMessage() {
        return message;
    }
}