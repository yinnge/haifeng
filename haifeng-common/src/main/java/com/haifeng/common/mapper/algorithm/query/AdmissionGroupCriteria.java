package com.haifeng.common.mapper.algorithm.query;

import com.haifeng.common.enums.AdmissionGroupSort;
import lombok.Builder;
import lombok.Value;

import java.util.List;

/** 专业组与跨组专业的分页、候选查询与计数共用的 SQL 参数。 */
@Value
@Builder
public class AdmissionGroupCriteria {
    String province;
    String batchAliases;
    short startYear;
    short endYear;
    /** 考生可见的专业组科类（本科类 + 不分文理）；App 入参应预先校验科类。 */
    List<String> subjectCategories;
    String userSubjects;
    /** 该省选考科目池（PG 数组字面量，如 {物理,化学,生物,政治,历史,地理,技术}），用于校验组内选科要求里的科目是否合法 */
    String groupSubjects;
    boolean unrestrictedSubjectsOnly;
    List<String> requiredSubjects;
    String universityName;
    String cityName;
    String groupName;
    String enrollmentCode;
    /** 招生类型筛选：同一字段内任一命中（OR），与其他条件 AND；空表示不筛选。 */
    List<String> planTypes;
    AdmissionGroupSort sort;
    List<Location> locations;
    List<String> tags;
    List<String> famousUnion;
    List<String> nature;
    List<String> educationLevel;
    List<String> category;
    List<String> department;
    /** 由服务端配置解析的当前学科评估轮次，不接受 App 请求传入。 */
    String evaluationRound;
    List<String> evaluationGrades;
    List<Long> catalogMajorIds;
    List<String> includeConstraintNames;
    List<String> excludeConstraintNames;
    Integer minTuition;
    Integer maxTuition;

    public boolean isAdmissionDetailFilter() {
        return isCatalogMajorFilter() || hasValues(includeConstraintNames) || hasValues(excludeConstraintNames)
                || isTuitionFilter();
    }

    public boolean isTuitionFilter() {
        return minTuition != null || maxTuition != null;
    }

    public boolean isSubjectCategoryFilter() {
        return hasValues(subjectCategories);
    }

    public boolean isCatalogMajorFilter() {
        return hasValues(catalogMajorIds);
    }

    public boolean isUniversityFilter() {
        return hasValues(locations) || hasValues(tags) || hasValues(famousUnion)
                || hasValues(nature) || hasValues(educationLevel) || hasValues(category)
                || hasValues(department);
    }

    public boolean isLocationFilter() {
        return hasValues(locations);
    }

    private static boolean hasValues(List<?> values) {
        return values != null && !values.isEmpty();
    }

    @Value
    public static class Location {
        String provinceName;
        List<String> cities;
    }
}
