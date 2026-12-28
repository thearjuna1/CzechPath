package com.czechpath.auth;

import java.awt.image.BufferedImage;
import javax.imageio.IIOException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AvatarStorageService {
    private static final long MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_DIMENSION = 2048;
    private final Path storageDirectory;

    public AvatarStorageService(@Value("${czechpath.avatar-storage-dir:data/avatars}") String directory) {
        storageDirectory = Path.of(directory).toAbsolutePath().normalize();
    }

    public String store(MultipartFile upload) {
        if (upload == null || upload.isEmpty() || upload.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Choose a non-empty PNG or JPEG image no larger than 2 MB.");
        }
        try (var input = upload.getInputStream();
             ImageInputStream imageInput = ImageIO.createImageInputStream(input)) {
            if (imageInput == null) {
                throw invalidImage();
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) {
                throw invalidImage();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(imageInput, true, true);
                String format = reader.getFormatName();
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (!(format.equalsIgnoreCase("png") || format.equalsIgnoreCase("jpeg"))
                        || width < 1 || height < 1
                        || width > MAX_DIMENSION || height > MAX_DIMENSION
                        || (long) width * height > (long) MAX_DIMENSION * MAX_DIMENSION) {
                    throw invalidImage();
                }
                BufferedImage image = reader.read(0);
                if (image == null) {
                    throw invalidImage();
                }
                Files.createDirectories(storageDirectory);
                String fileName = UUID.randomUUID() + ".png";
                Path destination = storageDirectory.resolve(fileName).normalize();
                if (!destination.startsWith(storageDirectory) || !ImageIO.write(image, "png", destination.toFile())) {
                    throw new IOException("Avatar image could not be encoded.");
                }
                return fileName;
            } finally {
                reader.dispose();
            }
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (IIOException exception) {
            throw invalidImage();
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "The avatar could not be saved.", exception);
        }
    }

    public byte[] read(String fileName) {
        Path file = resolve(fileName);
        try {
            return Files.readAllBytes(file);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No profile avatar is available.");
        }
    }

    public void deleteIfPresent(String fileName) {
        if (fileName == null) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(fileName));
        } catch (IOException exception) {
            throw new IllegalStateException("Could not remove test avatar.", exception);
        }
    }

    private Path resolve(String fileName) {
        if (fileName == null || !fileName.matches("[0-9a-fA-F-]{36}\\.png")) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No profile avatar is available.");
        }
        Path file = storageDirectory.resolve(fileName).normalize();
        if (!file.startsWith(storageDirectory)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No profile avatar is available.");
        }
        return file;
    }

    private static ResponseStatusException invalidImage() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Upload a valid PNG or JPEG image no larger than 2048 by 2048 pixels.");
    }
}
