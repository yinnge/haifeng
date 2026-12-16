package com.haifeng.app.vo.major;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

/** 专业目录下拉候选项。 */
public record MajorOptionVO(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String majorName,
        String majorCategory) {
}
