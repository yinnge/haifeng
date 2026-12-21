package com.haifeng.common.entity.algorithm;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

/** 专业组业务配置单例（id 固定为 1）。 */
@Data
@TableName("t_admission_group_config")
public class AdmissionGroupConfig {

    @TableId(type = IdType.INPUT)
    private Long id;
    private Short unifiedYear;
    private String evaluationRound;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
