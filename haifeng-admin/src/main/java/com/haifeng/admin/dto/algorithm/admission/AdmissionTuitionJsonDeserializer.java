package com.haifeng.admin.dto.algorithm.admission;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;

/** 学费仅接受 JSON 整数，避免 Jackson 把小数截断或把文本强制转为数值。 */
public class AdmissionTuitionJsonDeserializer extends JsonDeserializer<Integer> {

    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
            return context.reportInputMismatch(Integer.class, AdmissionMajorScoreAddDTO.TUITION_RANGE_MESSAGE);
        }
        try {
            return parser.getBigIntegerValue().intValueExact();
        } catch (ArithmeticException e) {
            return context.reportInputMismatch(Integer.class, AdmissionMajorScoreAddDTO.TUITION_RANGE_MESSAGE);
        }
    }
}
