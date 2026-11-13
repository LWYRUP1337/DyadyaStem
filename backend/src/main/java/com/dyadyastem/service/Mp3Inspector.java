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

@Component
public class Mp3Inspector {

    private final int maxDurationSec;

    public Mp3Inspector(AppProperties properties) {
        this.maxDurationSec = properties.limits().maxDurationSec();
    }

    public long check(Path file) {
        long seconds;
        try {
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
