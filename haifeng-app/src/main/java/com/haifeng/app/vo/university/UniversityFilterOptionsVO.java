package com.haifeng.app.vo.university;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** 已发布院校的动态筛选选项，选项值保留数据库原文。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UniversityFilterOptionsVO {

    private List<Location> locations;
    private List<String> tags;
    private List<String> famousUnion;
    private List<String> nature;
    private List<String> educationLevel;
    private List<String> category;
    private List<String> department;

    @Data
    @AllArgsConstructor
    public static class Location {
        private String provinceName;
        private List<String> cities;
    }
}
