package com.haifeng.app.vo.algorithm.admission;

import java.util.List;

/** 按当前考生档案可选的手动选科条件。 */
public record AdmissionSubjectFilterOptionsVO(String reformModel, String subjectCategory,
                                             boolean unrestrictedSubjectsAvailable, List<String> requiredSubjects) {
}
