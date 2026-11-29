package ru.ai.sin.models.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum RecruitmentWeeklyLoad {
    UP_TO_10("UP_TO_10"),
    H10_TO_19("H10_TO_19"),
    H20_TO_39("H20_TO_39"),
    H40_PLUS("H40_PLUS");

    private final String code;

    public static RecruitmentWeeklyLoad fromCode(String code) {
        for (RecruitmentWeeklyLoad value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown weekly load: " + code);
    }
}
