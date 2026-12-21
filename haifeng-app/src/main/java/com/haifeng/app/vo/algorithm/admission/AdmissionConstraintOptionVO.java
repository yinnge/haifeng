package com.haifeng.app.vo.algorithm.admission;

/** 可用于筛选招生目录的报考限制选项。 */
public record AdmissionConstraintOptionVO(String code, String name, String category, String severity) {
}
