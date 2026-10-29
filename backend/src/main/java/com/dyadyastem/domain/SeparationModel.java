package com.dyadyastem.domain;

public enum SeparationModel implements CodedEnum {
    HTDEMUCS("htdemucs"),
    HTDEMUCS_6S("htdemucs_6s");

    private final String code;

    SeparationModel(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }

    @jakarta.persistence.Converter
    public static class Converter extends CodedEnumConverter<SeparationModel> {

        public Converter() {
            super(SeparationModel.class);
        }
    }
}
