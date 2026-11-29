package ru.ai.sin.models.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum RecruitmentEngagement {
    FULL_TIME("FULL_TIME"),
    PART_TIME("PART_TIME"),
    PROJECT_WORK("PROJECT_WORK"),
    OTHER("OTHER");

    private final String code;

    public static RecruitmentEngagement fromCode(String code) {
        for (RecruitmentEngagement value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown engagement: " + code);
    }
}
