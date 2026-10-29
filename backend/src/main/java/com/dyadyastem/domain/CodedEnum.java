package com.dyadyastem.domain;

import java.util.Arrays;

import com.fasterxml.jackson.annotation.JsonValue;

public interface CodedEnum {

    @JsonValue
    String code();

    static <E extends Enum<E> & CodedEnum> E fromCode(Class<E> type, String code) {
        return Arrays.stream(type.getEnumConstants())
                .filter(e -> e.code().equals(code))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown " + type.getSimpleName() + ": " + code));
    }
}
