package com.czechpath.curriculum;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Pronunciation recordings on the local disk. The type is decided by the file's bytes, not its name. */
@Component
public class AudioStorage {
    private final Path directory;

    public AudioStorage(@Value("${czechpath.audio-storage-dir:data/audio}") String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    public record Stored(String fileName, String contentType) {
    }

    public Stored save(byte[] data) {
        String type = contentType(data);
        if (type == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upload an MP3, OGG or WAV recording.");
        }
        String name = UUID.randomUUID() + "." + type.substring(type.indexOf('/') + 1);
        try {
            Files.createDirectories(directory);
            Files.write(directory.resolve(name), data);
        } catch (IOException exception) {
            throw new IllegalStateException("The recording could not be saved.", exception);
        }
        return new Stored(name, type);
    }

    public byte[] read(String fileName) {
        try {
            return Files.readAllBytes(directory.resolve(fileName));
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recording not found.");
        }
    }

    public void delete(String fileName) {
        try {
            Files.deleteIfExists(directory.resolve(fileName));
        } catch (IOException exception) {
            throw new IllegalStateException("The recording could not be removed.", exception);
        }
    }

    static String contentType(byte[] data) {
        if (data.length < 12) {
            return null;
        }
        String start = new String(data, 0, 12, StandardCharsets.ISO_8859_1);
        if (start.startsWith("ID3") || (data[0] & 0xFF) == 0xFF && (data[1] & 0xE0) == 0xE0) {
            return "audio/mpeg";
        }
        if (start.startsWith("OggS")) {
            return "audio/ogg";
        }
        return start.startsWith("RIFF") && start.endsWith("WAVE") ? "audio/wav" : null;
    }
}
