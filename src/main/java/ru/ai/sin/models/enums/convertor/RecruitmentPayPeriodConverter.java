package ru.ai.sin.models.enums.convertor;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import ru.ai.sin.models.enums.RecruitmentPayPeriod;

@Converter(autoApply = true)
public class RecruitmentPayPeriodConverter implements AttributeConverter<RecruitmentPayPeriod, String> {

    @Override
    public String convertToDatabaseColumn(RecruitmentPayPeriod attribute) {
        return attribute == null ? null : attribute.getCode();
    }

    @Override
    public RecruitmentPayPeriod convertToEntityAttribute(String dbData) {
        return dbData == null ? null : RecruitmentPayPeriod.fromCode(dbData);
    }
}
