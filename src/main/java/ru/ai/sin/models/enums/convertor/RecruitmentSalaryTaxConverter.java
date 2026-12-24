package ru.ai.sin.models.enums.convertor;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import ru.ai.sin.models.enums.RecruitmentSalaryTax;

@Converter(autoApply = true)
public class RecruitmentSalaryTaxConverter implements AttributeConverter<RecruitmentSalaryTax, String> {

    @Override
    public String convertToDatabaseColumn(RecruitmentSalaryTax attribute) {
        return attribute == null ? null : attribute.getCode();
    }

    @Override
    public RecruitmentSalaryTax convertToEntityAttribute(String dbData) {
        return dbData == null ? null : RecruitmentSalaryTax.fromCode(dbData);
    }
}
