package com.dyadyastem.domain;

public enum StemType implements CodedEnum {
    VOCALS("vocals"),
    DRUMS("drums"),
    BASS("bass"),
    OTHER("other"),
    GUITAR("guitar"),
    PIANO("piano");

    private final String code;

    StemType(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }

    @jakarta.persistence.Converter
    public static class Converter extends CodedEnumConverter<StemType> {

        public Converter() {
            super(StemType.class);
        }
    }
}
