package com.haifeng.app.controller.algorithm.pdf;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.haifeng.app.dto.algorithm.pdf.PdfRecordQueryDTO;
import com.haifeng.app.service.algorithm.pdf.PdfReportService;
import com.haifeng.app.vo.algorithm.pdf.PdfRecordDetailVO;
import com.haifeng.app.vo.algorithm.pdf.PdfRecordListVO;
import com.haifeng.app.vo.algorithm.pdf.PdfSectionPageVO;
import com.haifeng.common.annotation.RequireLogin;
import com.haifeng.common.annotation.RequireVipOrTeacher;
import com.haifeng.common.response.R;
import com.haifeng.common.service.ai.AiQuotaService;
import com.haifeng.common.util.SecurityUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/v1/app/algorithm/pdf")
@RequiredArgsConstructor
@RequireLogin
public class PdfPlanController {

    private final PdfReportService pdfReportService;
    private final AiQuotaService quotaService;

    /**
     * 生成 PDF 报告（SSE 流式返回进度）
     */
    @PostMapping(value = "/generate/{planId}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @RequireVipOrTeacher
    public Flux<ServerSentEvent<String>> generateReport(@PathVariable Integer planId) {
        Long userId = SecurityUtil.getCurrentMemberId();
        return pdfReportService.generateReport(userId, planId);
    }

    /**
     * 历史报告记录列表（分页）
     */
    @GetMapping("/records")
    public R<IPage<PdfRecordListVO>> pageRecords(@Valid PdfRecordQueryDTO dto) {
        Long userId = SecurityUtil.getCurrentMemberId();
        return R.ok(pdfReportService.pageRecords(userId, dto));
    }

    /**
     * 报告记录详情
     */
    @GetMapping("/records/{recordId}")
    public R<PdfRecordDetailVO> getRecordDetail(@PathVariable Integer recordId) {
        Long userId = SecurityUtil.getCurrentMemberId();
        return R.ok(pdfReportService.getRecordDetail(userId, recordId));
    }

    /**
     * 报告章节目录（含各章节在 PDF 中的起始页码，前端目录栏点击跳页用）
     */
    @GetMapping("/records/{recordId}/section-pages")
    public R<List<PdfSectionPageVO>> getSectionPages(@PathVariable Integer recordId) {
        Long userId = SecurityUtil.getCurrentMemberId();
        return R.ok(pdfReportService.getSectionPages(userId, recordId));
    }

    /**
     * 下载/查看 PDF 报告（浏览器内联显示）
     */
    @GetMapping("/records/{recordId}/pdf")
    public ResponseEntity<byte[]> downloadPdf(@PathVariable Integer recordId) {
        Long userId = SecurityUtil.getCurrentMemberId();
        byte[] pdfBytes = pdfReportService.renderPdf(userId, recordId);
        String filename = pdfReportService.getDownloadFilename(userId, recordId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDispositionFormData("inline", filename + ".pdf");
        headers.setContentLength(pdfBytes.length);
        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }

    /**
     * 重新生成 PDF 报告（SSE 流式返回进度）
     */
    @PostMapping(value = "/records/{recordId}/regenerate", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @RequireVipOrTeacher
    public Flux<ServerSentEvent<String>> regenerateReport(@PathVariable Integer recordId) {
        Long userId = SecurityUtil.getCurrentMemberId();
        return pdfReportService.regenerateReport(userId, recordId);
    }

    /**
     * 删除报告记录（软删除）
     */
    @DeleteMapping("/records/{recordId}")
    public R<Void> deleteRecord(@PathVariable Integer recordId) {
        Long userId = SecurityUtil.getCurrentMemberId();
        pdfReportService.deleteRecord(userId, recordId);
        return R.ok();
    }

    /**
     * 查询当前用户 PDF 生成配额（累计获赠 / 已用 / 剩余；付费成功或授予老师时发放，不按日重置）
     */
    @GetMapping("/quota")
    public R<AiQuotaService.QuotaStatus> getQuota() {
        Long userId = SecurityUtil.getCurrentMemberId();
        return R.ok(quotaService.getQuotaStatus(userId));
    }
}
