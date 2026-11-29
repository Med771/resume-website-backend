package ru.ai.sin.models.enums.convertor;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import ru.ai.sin.models.enums.RecruitmentEngagement;

@Converter(autoApply = true)
public class RecruitmentEngagementConverter implements AttributeConverter<RecruitmentEngagement, String> {

    @Override
    public String convertToDatabaseColumn(RecruitmentEngagement attribute) {
        return attribute == null ? null : attribute.getCode();
    }

    @Override
    public RecruitmentEngagement convertToEntityAttribute(String dbData) {
        return dbData == null ? null : RecruitmentEngagement.fromCode(dbData);
    }
}
