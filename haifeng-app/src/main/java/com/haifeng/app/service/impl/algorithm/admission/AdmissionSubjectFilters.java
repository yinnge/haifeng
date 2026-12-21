package com.haifeng.app.service.impl.algorithm.admission;

import com.haifeng.app.vo.algorithm.admission.AdmissionSubjectFilterOptionsVO;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.enums.ReformModelEnum;
import com.haifeng.common.exception.BusinessException;
import com.haifeng.common.response.ResultCode;
import com.haifeng.common.service.algorithm.ProvinceReformService;
import com.haifeng.common.service.algorithm.matcher.SubjectMatcher;
import com.haifeng.common.util.SubjectCategoryUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** 选科查询和候选项共用的档案校验，不改动其他业务对档案的解析。 */
@Component
@RequiredArgsConstructor
class AdmissionSubjectFilters {
    private static final Set<String> RESELECT_SUBJECTS = Set.of("化学", "生物", "政治", "地理");

    private final SubjectMatcher subjectMatcher;
    /** 3+3 选考科目池按考生省份读取（默认六科，浙江七选三含「技术」） */
    private final ProvinceReformService provinceReformService;

    Profile resolve(MemberGaokao archive) {
        String model = archive.getReformModel();
        String category = SubjectCategoryUtil.resolve(archive);
        String first = trim(archive.getSubjectType());
        String second = trim(archive.getSecondSubjectType());
        String third = trim(archive.getThirdSubjectType());
        List<String> options;
        if (ReformModelEnum.THREE_PLUS_ONE_PLUS_TWO.getValue().equals(model)) {
            if (SubjectCategoryUtil.PHYSICS.equals(category)) {
                first = "物理";
            } else if (SubjectCategoryUtil.HISTORY.equals(category)) {
                first = "历史";
            } else {
                throw incompleteArchive();
            }
            second = allowed(second, RESELECT_SUBJECTS);
            third = allowed(third, RESELECT_SUBJECTS);
            options = nonNullDistinct(second, third);
        } else if (ReformModelEnum.THREE_PLUS_THREE.getValue().equals(model)) {
            Set<String> electives = electiveSubjects(archive.getGaokaoProvince());
            first = allowed(first, electives);
            second = allowed(second, electives);
            third = allowed(third, electives);
            options = nonNullDistinct(first, second, third);
        } else if (ReformModelEnum.TRADITIONAL.getValue().equals(model)
                && (SubjectCategoryUtil.ARTS.equals(category) || SubjectCategoryUtil.SCIENCE.equals(category))) {
            first = category;
            second = null;
            third = null;
            options = List.of();
        } else {
            throw incompleteArchive();
        }

        MemberGaokao knownSubjects = MemberGaokao.builder().subjectType(first)
                .secondSubjectType(second).thirdSubjectType(third).build();
        return new Profile(model, category, options, subjectMatcher.resolveComparableSubjects(knownSubjects));
    }

    private Set<String> electiveSubjects(String province) {
        List<String> pool = provinceReformService.getSubjectPool(province);
        return Set.copyOf(pool == null || pool.isEmpty() ? ProvinceReformService.DEFAULT_SUBJECT_POOL : pool);
    }

    private static String trim(String subject) {
        return subject == null ? null : subject.strip();
    }

    private static String allowed(String subject, Set<String> subjects) {
        return subject != null && subjects.contains(subject) ? subject : null;
    }

    private static List<String> nonNullDistinct(String... subjects) {
        return Stream.of(subjects).filter(subject -> subject != null).distinct().toList();
    }

    private static BusinessException incompleteArchive() {
        return new BusinessException(ResultCode.BAD_REQUEST, "无法确认考生科类，请补全高考档案的改革模式和科目信息");
    }

    record Profile(String reformModel, String subjectCategory, List<String> options, List<String> comparableSubjects) {
        List<String> validateRequiredSubjects(List<String> required, boolean unrestrictedOnly) {
            if (required == null || required.isEmpty()) {
                return List.of();
            }
            if (unrestrictedOnly) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "不限选科不能与必选科目同时筛选");
            }
            if (!options.containsAll(required)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "必选科目须来自当前高考档案可选项");
            }
            return required.stream().distinct().toList();
        }

        AdmissionSubjectFilterOptionsVO toOptions() {
            return new AdmissionSubjectFilterOptionsVO(reformModel, subjectCategory, true, options);
        }
    }
}
