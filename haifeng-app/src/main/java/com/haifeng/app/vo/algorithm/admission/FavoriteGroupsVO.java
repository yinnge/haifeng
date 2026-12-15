package com.haifeng.app.vo.algorithm.admission;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * 我的收藏专业组列表返回体。
 *
 * <p>收藏表只存专业组 id，不存字段快照。后台改数据后收藏点进去拿到的是实时值；
 * 但后台删除/下架后组已查不到，收藏记录仍留在 t_member_favorite 中——
 * 这部分通过 {@link #invalidIds} 单独告诉前端，由前端提示并一键清理，避免静默消失。</p>
 */
@Data
@Builder
public class FavoriteGroupsVO {

    /** 仍有效的收藏专业组，按收藏时间倒序，安全系数口径与专业组列表一致 */
    private List<AdmissionGroupPageVO> groups;

    /** 已下架/删除的收藏 targetId（组已不存在，但收藏记录仍在），供前端提示并一键清理 */
    private List<Long> invalidIds;
}
