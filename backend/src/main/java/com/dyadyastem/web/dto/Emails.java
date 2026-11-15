package com.dyadyastem.web.dto;

import java.util.Locale;

/** Email хранится в нижнем регистре и без пробелов по краям (контракт, сущность User). */
final class Emails {

    private Emails() {
    }

    static String normalize(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
