package com.haifeng.admin.vo.algorithm.config;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

@Data
public class ScoreLineListVO {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    private String province;

    private Short year;

    private String subjectType;

    private String lineType;

    private Integer score;

    private Integer rankLine;

    private String caliber;

    private Boolean isDeleted;
}
