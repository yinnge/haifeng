package com.haifeng.app.vo.company;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * C 端关联分公司简项（主公司 + 同级分公司，仅返回 id 与名称供跳转）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EnterpriseBranchVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 雪花 ID：序列化为字符串，避免前端 JS Number 精度丢失 */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    private String enterpriseName;

    /** 是否主公司（总部） */
    private Boolean isPrimary;
}
