package ru.ai.sin.models.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum RecruitmentSalaryTax {
    GROSS("GROSS"),
    NET("NET");

    private final String code;

    public static RecruitmentSalaryTax fromCode(String code) {
        for (RecruitmentSalaryTax value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown salary tax: " + code);
    }
}
