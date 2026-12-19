package ru.ai.sin.models.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum RecruitmentPayPeriod {
    HOUR("HOUR"),
    DAY("DAY"),
    MONTH("MONTH"),
    PROJECT("PROJECT");

    private final String code;

    public static RecruitmentPayPeriod fromCode(String code) {
        for (RecruitmentPayPeriod value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown pay period: " + code);
    }
}
