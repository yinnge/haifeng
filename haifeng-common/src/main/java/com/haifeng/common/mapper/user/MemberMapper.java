package com.haifeng.common.mapper.user;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.haifeng.common.entity.user.Member;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.OffsetDateTime;

@Mapper
public interface MemberMapper extends BaseMapper<Member> {

    @Update("UPDATE t_member SET referrer_username = #{referrerUsername}, updated_at = #{updatedAt} " +
            "WHERE referrer_id = #{referrerId} AND is_deleted = false")
    int updateReferrerUsername(@Param("referrerId") Long referrerId,
                               @Param("referrerUsername") String referrerUsername,
                               @Param("updatedAt") OffsetDateTime updatedAt);

    /**
     * 发放 PDF 导出次数（原子累加，绕过 @Version 乐观锁避免并发冲突）
     */
    @Update("UPDATE t_member SET pdf_quota = pdf_quota + #{amount}, " +
            "pdf_quota_total = pdf_quota_total + #{amount}, updated_at = #{now} " +
            "WHERE id = #{memberId} AND is_deleted = false")
    int grantPdfQuota(@Param("memberId") Long memberId,
                      @Param("amount") int amount,
                      @Param("now") OffsetDateTime now);

    /**
     * 消费 1 次 PDF 导出次数（仅当剩余 > 0，原子扣减）
     */
    @Update("UPDATE t_member SET pdf_quota = pdf_quota - 1, updated_at = #{now} " +
            "WHERE id = #{memberId} AND is_deleted = false AND pdf_quota > 0")
    int consumePdfQuota(@Param("memberId") Long memberId,
                        @Param("now") OffsetDateTime now);

    /**
     * 回退 1 次 PDF 导出次数（仅当剩余 < 累计获赠，防止超额回退）
     */
    @Update("UPDATE t_member SET pdf_quota = pdf_quota + 1, updated_at = #{now} " +
            "WHERE id = #{memberId} AND is_deleted = false AND pdf_quota < pdf_quota_total")
    int refundPdfQuota(@Param("memberId") Long memberId,
                       @Param("now") OffsetDateTime now);

    /**
     * 撤销订单时回收本次发放的次数（最多回收当前仍剩余的部分，不产生负数）
     */
    @Update("UPDATE t_member SET pdf_quota = pdf_quota - LEAST(#{amount}, pdf_quota), " +
            "pdf_quota_total = pdf_quota_total - LEAST(#{amount}, pdf_quota), updated_at = #{now} " +
            "WHERE id = #{memberId} AND is_deleted = false")
    int reclaimPdfQuota(@Param("memberId") Long memberId,
                        @Param("amount") int amount,
                        @Param("now") OffsetDateTime now);
}
