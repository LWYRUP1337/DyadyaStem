package com.dyadyastem.domain;

public enum ProjectStatus implements CodedEnum {
    PROCESSING("processing"),
    READY("ready"),
    ERROR("error");

    private final String code;

    ProjectStatus(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }

    @jakarta.persistence.Converter
    public static class Converter extends CodedEnumConverter<ProjectStatus> {

        public Converter() {
            super(ProjectStatus.class);
        }
    }
}
