package ru.ai.sin.models.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum RecruitmentPaperwork {
    SELF_EMPLOYED("SELF_EMPLOYED"),
    LABOR_CODE("LABOR_CODE"),
    OTHER("OTHER");

    private final String code;

    public static RecruitmentPaperwork fromCode(String code) {
        for (RecruitmentPaperwork value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown paperwork: " + code);
    }
}
