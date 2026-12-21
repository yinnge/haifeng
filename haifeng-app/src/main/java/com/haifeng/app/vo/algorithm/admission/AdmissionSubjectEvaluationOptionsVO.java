package com.haifeng.app.vo.algorithm.admission;

import java.util.List;

/** 当前评估轮次及实际存在的院校学科评级，不代表招生专业本身的评级。 */
public record AdmissionSubjectEvaluationOptionsVO(String evaluationRound, List<String> evaluationGrades) {
}
