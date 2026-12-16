package com.haifeng.app.dto.major;

import jakarta.validation.constraints.Size;
import lombok.Data;

/** 专业目录候选项查询（不分页）。 */
@Data
public class MajorOptionQueryDTO {

    private String majorType;

    @Size(max = 50, message = "专业类别最长50个字符")
    private String majorCategory;

    @Size(max = 50, message = "专业名称关键词最长50个字符")
    private String keyword;
}
