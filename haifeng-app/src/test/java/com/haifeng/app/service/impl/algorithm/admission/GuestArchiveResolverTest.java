package com.haifeng.app.service.impl.algorithm.admission;

import com.haifeng.app.dto.algorithm.admission.GuestArchiveQueryDTO;
import com.haifeng.common.entity.algorithm.MemberGaokao;
import com.haifeng.common.mapper.algorithm.MemberGaokaoMapper;
import com.haifeng.common.service.algorithm.ProvinceReformService;
import com.haifeng.common.util.SecurityUtil;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GuestArchiveResolverTest {
    @Test
    void resolvesGuestYearAndReformFromTheSuppliedConfigurationYear() {
        MemberGaokaoMapper mapper = mock(MemberGaokaoMapper.class);
        ProvinceReformService reform = mock(ProvinceReformService.class);
        when(reform.getReformModel("山西", (short) 2027)).thenReturn("3+1+2");
        GuestArchiveQueryDTO dto = new GuestArchiveQueryDTO();
        dto.setGaokaoProvince("山西");
        dto.setScore(520);
        dto.setGaokaoYear((short) 2025);

        try (var security = mockStatic(SecurityUtil.class)) {
            security.when(SecurityUtil::getCurrentMemberId).thenReturn(null);
            MemberGaokao archive = new GuestArchiveResolver(mapper, reform).resolve(dto, (short) 2027);

            assertThat(archive.getGaokaoYear()).isEqualTo((short) 2027);
            assertThat(archive.getReformModel()).isEqualTo("3+1+2");
        }
        verifyNoInteractions(mapper);
    }
}
