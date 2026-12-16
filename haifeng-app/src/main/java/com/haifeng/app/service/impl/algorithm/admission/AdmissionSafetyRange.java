package com.haifeng.app.service.impl.algorithm.admission;

import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.response.ResultCode;

import java.math.BigDecimal;
import java.util.Comparator;

/** 组和明细查询共用的左闭右开安全系数区间。 */
record AdmissionSafetyRange(BigDecimal min, BigDecimal max) {

    AdmissionSafetyRange {
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST);
        }
    }

    boolean specified() {
        return min != null || max != null;
    }

    boolean includes(BigDecimal level) {
        if (!specified()) {
            return true;
        }
        return level != null
                && (min == null || level.compareTo(min) >= 0)
                && (max == null || level.compareTo(max) < 0);
    }

    static Comparator<BigDecimal> order(boolean ascending) {
        Comparator<BigDecimal> order = ascending ? Comparator.naturalOrder() : Comparator.reverseOrder();
        return Comparator.nullsLast(order);
    }
}
