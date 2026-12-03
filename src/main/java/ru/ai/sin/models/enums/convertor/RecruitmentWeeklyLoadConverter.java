package ru.ai.sin.models.enums.convertor;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import ru.ai.sin.models.enums.RecruitmentWeeklyLoad;

@Converter(autoApply = true)
public class RecruitmentWeeklyLoadConverter implements AttributeConverter<RecruitmentWeeklyLoad, String> {

    @Override
    public String convertToDatabaseColumn(RecruitmentWeeklyLoad attribute) {
        return attribute == null ? null : attribute.getCode();
    }

    @Override
    public RecruitmentWeeklyLoad convertToEntityAttribute(String dbData) {
        return dbData == null ? null : RecruitmentWeeklyLoad.fromCode(dbData);
    }
}
