package com.dyadyastem.service;

import java.io.IOException;
import java.nio.file.Path;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import com.dyadyastem.config.AppProperties;
import com.mpatric.mp3agic.InvalidDataException;
import com.mpatric.mp3agic.Mp3File;
import com.mpatric.mp3agic.UnsupportedTagException;

/**
 * Проверка загруженного файла (ФТ-5, БЭК-2.2): это mp3 и он не длиннее {@code MAX_DURATION_SEC}.
 * Тип определяется по содержимому (MPEG-кадры), а не по расширению или Content-Type.
 */
@Component
public class Mp3Inspector {

    private final int maxDurationSec;

    public Mp3Inspector(AppProperties properties) {
        this.maxDurationSec = properties.limits().maxDurationSec();
    }

    /** @return длительность в секундах; {@code 400} — не mp3 или битый, {@code 413} — длиннее лимита */
    public long check(Path file) {
        long seconds;
        try {
            // mp3agic проходит по всем кадрам: без валидных MPEG-кадров бросает InvalidDataException
            seconds = new Mp3File(file.toFile()).getLengthInSeconds();
        } catch (InvalidDataException | UnsupportedTagException | IOException | RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid_mp3");
        }
        if (seconds <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid_mp3");
        }
        if (seconds > maxDurationSec) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "file_too_large");
        }
        return seconds;
    }
}
