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
    boolean subjectFilter;
    String userSubjects;
    String universityName;
    String cityName;
    String groupName;
    String enrollmentCode;
    AdmissionGroupSort sort;
    List<Location> locations;
    List<String> tags;
    List<String> famousUnion;
    List<String> nature;
    List<String> educationLevel;
    List<String> category;
    List<String> department;
    List<Long> catalogMajorIds;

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
