package ru.ai.sin.models.enums.convertor;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import ru.ai.sin.models.enums.RecruitmentPaperwork;

@Converter(autoApply = true)
public class RecruitmentPaperworkConverter implements AttributeConverter<RecruitmentPaperwork, String> {

    @Override
    public String convertToDatabaseColumn(RecruitmentPaperwork attribute) {
        return attribute == null ? null : attribute.getCode();
    }

    @Override
    public RecruitmentPaperwork convertToEntityAttribute(String dbData) {
        return dbData == null ? null : RecruitmentPaperwork.fromCode(dbData);
    }
}
