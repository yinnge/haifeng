package com.haifeng.common.enums;

/**
 * 一分一段位次查询三态。
 * <p>不能用 0 或 null 静默表示未查到：位次未知时概率不可用，低于分段表最低段应单独提示。</p>
 */
public enum ScoreRankLookupStatus {

    /** 查到对应分数行（含回溯近 5 年的情况） */
    FOUND(""),
    /** 分段表中有该分数段及以上的数据，但该分数没有对应行，且近 5 年也未查到 */
    NOT_FOUND("位次未知，概率不可用"),
    /** 分数低于该省当年分段表的最低段 */
    OUT_OF_RANGE("分数低于分段表最低段");

    private final String message;

    ScoreRankLookupStatus(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }
}
