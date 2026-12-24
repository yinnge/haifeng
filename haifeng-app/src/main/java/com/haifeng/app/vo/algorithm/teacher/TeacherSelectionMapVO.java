package com.haifeng.app.vo.algorithm.teacher;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 学生已选专业组回显项（供前端在专业组查询页标记选中态）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeacherSelectionMapVO {

    private Integer groupId;

    private String groupName;

    /** 该专业组下已选的专业代码列表 */
    private List<String> majorCodes;
}
