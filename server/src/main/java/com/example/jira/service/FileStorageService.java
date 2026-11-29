package com.example.jira.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.ByteArrayInputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileStorageService {

    private static final long MAX_AVATAR_SIZE_BYTES = 5 * 1024 * 1024; // 5 MB
    private static final List<String> ALLOWED_IMAGE_TYPES = List.of(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "image/webp"
    );
    private static final List<String> ALLOWED_EXTENSIONS = List.of(
            ".jpg",
            ".jpeg",
            ".png",
            ".webp"
    );

    private static final long MAX_ATTACHMENT_SIZE_BYTES = 10 * 1024 * 1024; // 10 MB
    private static final List<String> ALLOWED_ATTACHMENT_EXTENSIONS = List.of(
            ".pdf",
            ".png",
            ".jpg",
            ".jpeg",
            ".docx"
    );

    private final Path avatarStorageLocation;
    private final Path attachmentStorageLocation;

    public FileStorageService(@Value("${app.upload.dir:uploads}") String uploadDir) {
        this.avatarStorageLocation = Paths.get(uploadDir, "avatars").toAbsolutePath().normalize();
        this.attachmentStorageLocation = Paths.get(uploadDir, "attachments").toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.avatarStorageLocation);
            Files.createDirectories(this.attachmentStorageLocation);
        } catch (IOException e) {
            throw new RuntimeException("Could not create the upload directories", e);
        }
    }

    public String saveAvatar(String userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please select an image file to upload");
        }

        if (file.getSize() > MAX_AVATAR_SIZE_BYTES) {
            throw new IllegalArgumentException("File size exceeds maximum allowed limit of 5 MB");
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_IMAGE_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Invalid file format. Only JPG, JPEG, PNG, and WEBP images are allowed");
        }

        String originalFilename = file.getOriginalFilename();
        String extension = getFileExtension(originalFilename);
        if (!ALLOWED_EXTENSIONS.contains(extension.toLowerCase())) {
            throw new IllegalArgumentException("Invalid file extension. Only JPG, JPEG, PNG, and WEBP are allowed");
        }

        byte[] content;
        try (InputStream input = file.getInputStream()) {
            content = input.readNBytes((int) MAX_AVATAR_SIZE_BYTES + 1);
        } catch (IOException e) {
            throw new RuntimeException("Failed to read uploaded avatar image", e);
        }
        if (content.length == 0 || content.length > MAX_AVATAR_SIZE_BYTES
                || !matchesImageContent(content, extension, contentType)) {
            throw new IllegalArgumentException("Uploaded file content is not a valid image of the selected type");
        }

        String safeFilename = "avatar-" + (userId != null ? userId : "user") + "-" + UUID.randomUUID() + extension;
        Path targetLocation = this.avatarStorageLocation.resolve(safeFilename).normalize();

        if (!targetLocation.startsWith(this.avatarStorageLocation)) {
            throw new SecurityException("Invalid file path detected");
        }

        try {
            Files.write(targetLocation, content);
        } catch (IOException e) {
            throw new RuntimeException("Failed to store uploaded avatar image", e);
        }

        return "/api/uploads/avatars/" + safeFilename;
    }

    public Resource loadAvatar(String fileName) {
        if (fileName == null || fileName.isBlank() || fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
            throw new IllegalArgumentException("Invalid avatar filename");
        }

        try {
            Path filePath = this.avatarStorageLocation.resolve(fileName).normalize();
            if (!filePath.startsWith(this.avatarStorageLocation)) {
                throw new SecurityException("Access to path is denied");
            }

            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            } else {
                throw new IllegalArgumentException("Avatar image not found: " + fileName);
            }
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException("Avatar image not found: " + fileName, e);
        }
    }

    public void deleteOldAvatar(String avatarUrl) {
        if (avatarUrl == null || !avatarUrl.startsWith("/api/uploads/avatars/")) {
            return;
        }

        String fileName = avatarUrl.substring("/api/uploads/avatars/".length());
        if (fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
            return;
        }

        try {
            Path filePath = this.avatarStorageLocation.resolve(fileName).normalize();
            if (filePath.startsWith(this.avatarStorageLocation)) {
                Files.deleteIfExists(filePath);
            }
        } catch (IOException ignored) {
        }
    }

    private String getFileExtension(String filename) {
        if (filename == null || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf(".")).toLowerCase();
    }

    private boolean matchesImageContent(byte[] content, String extension, String declaredContentType) {
        String normalizedExtension = extension.toLowerCase();
        String expectedType = normalizedExtension.equals(".jpg") || normalizedExtension.equals(".jpeg")
                ? "image/jpeg"
                : normalizedExtension.equals(".png") ? "image/png" : "image/webp";
        String normalizedDeclaredType = declaredContentType.toLowerCase(Locale.ROOT);
        if (normalizedDeclaredType.equals("image/jpg")) {
            normalizedDeclaredType = "image/jpeg";
        }
        if (!normalizedDeclaredType.equals(expectedType)) {
            return false;
        }

        if (expectedType.equals("image/png")) {
            byte[] signature = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
            if (content.length < signature.length) {
                return false;
            }
            for (int i = 0; i < signature.length; i++) {
                if (content[i] != signature[i]) {
                    return false;
                }
            }
        } else if (expectedType.equals("image/jpeg")) {
            if (content.length < 3 || (content[0] & 0xff) != 0xff
                    || (content[1] & 0xff) != 0xd8 || (content[2] & 0xff) != 0xff) {
                return false;
            }
        }

        if (expectedType.equals("image/png") || expectedType.equals("image/jpeg")) {
            try (ImageInputStream imageInput = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
                if (imageInput == null) {
                    return false;
                }
                Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
                if (!readers.hasNext()) {
                    return false;
                }
                ImageReader reader = readers.next();
                try {
                    reader.setInput(imageInput, true, true);
                    int width = reader.getWidth(0);
                    int height = reader.getHeight(0);
                    return width > 0 && height > 0 && (long) width * height <= 16_000_000L
                            && reader.read(0) != null;
                } finally {
                    reader.dispose();
                }
            } catch (IOException e) {
                return false;
            }
        }
        if (!expectedType.equals("image/webp") || content.length < 20
                || content[0] != 'R' || content[1] != 'I' || content[2] != 'F' || content[3] != 'F'
                || content[8] != 'W' || content[9] != 'E' || content[10] != 'B' || content[11] != 'P') {
            return false;
        }

        long declaredLength = Integer.toUnsignedLong(
                (content[4] & 0xff) | ((content[5] & 0xff) << 8)
                        | ((content[6] & 0xff) << 16) | ((content[7] & 0xff) << 24));
        if (declaredLength != content.length - 8L) {
            return false;
        }
        String chunkType = new String(content, 12, 4, java.nio.charset.StandardCharsets.US_ASCII);
        if (!List.of("VP8 ", "VP8L", "VP8X").contains(chunkType)) {
            return false;
        }
        long chunkSize = Integer.toUnsignedLong(
                (content[16] & 0xff) | ((content[17] & 0xff) << 8)
                        | ((content[18] & 0xff) << 16) | ((content[19] & 0xff) << 24));
        return chunkSize <= content.length - 20L;
    }

    // =========================
    // ATTACHMENTS
    // =========================
    public String saveAttachment(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please select a file to upload");
        }

        if (file.getSize() > MAX_ATTACHMENT_SIZE_BYTES) {
            throw new IllegalArgumentException("File size exceeds maximum allowed limit of 10 MB");
        }

        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || originalFilename.isBlank()) {
            throw new IllegalArgumentException("Original filename is required");
        }

        String extension = getFileExtension(originalFilename);
        if (!ALLOWED_ATTACHMENT_EXTENSIONS.contains(extension.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Invalid file extension. Only PDF, PNG, JPG, JPEG, and DOCX files are allowed");
        }

        String contentType = file.getContentType();
        if (contentType == null || contentType.isBlank()) {
            contentType = "application/octet-stream";
        }

        byte[] content;
        try (InputStream input = file.getInputStream()) {
            content = input.readNBytes((int) MAX_ATTACHMENT_SIZE_BYTES + 1);
        } catch (IOException e) {
            throw new RuntimeException("Failed to read uploaded attachment file", e);
        }

        if (content.length == 0 || content.length > MAX_ATTACHMENT_SIZE_BYTES
                || !matchesAttachmentContent(content, extension, contentType)) {
            throw new IllegalArgumentException("Uploaded file content is not a valid file of the selected type");
        }

        String safeStoredFilename = "att-" + UUID.randomUUID() + extension.toLowerCase(Locale.ROOT);
        Path targetLocation = this.attachmentStorageLocation.resolve(safeStoredFilename).normalize();

        if (!targetLocation.startsWith(this.attachmentStorageLocation)) {
            throw new SecurityException("Invalid file path detected");
        }

        try {
            Files.write(targetLocation, content);
        } catch (IOException e) {
            throw new RuntimeException("Failed to store uploaded attachment file", e);
        }

        return safeStoredFilename;
    }

    public Resource loadAttachment(String storedFilename) {
        if (storedFilename == null || storedFilename.isBlank()
                || storedFilename.contains("..") || storedFilename.contains("/") || storedFilename.contains("\\")) {
            throw new IllegalArgumentException("Invalid attachment filename");
        }

        try {
            Path filePath = this.attachmentStorageLocation.resolve(storedFilename).normalize();
            if (!filePath.startsWith(this.attachmentStorageLocation)) {
                throw new SecurityException("Access to path is denied");
            }

            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            } else {
                throw new IllegalArgumentException("Attachment file not found: " + storedFilename);
            }
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException("Attachment file not found: " + storedFilename, e);
        }
    }

    public void deleteAttachment(String storedFilename) {
        if (storedFilename == null || storedFilename.isBlank()
                || storedFilename.contains("..") || storedFilename.contains("/") || storedFilename.contains("\\")) {
            return;
        }

        try {
            Path filePath = this.attachmentStorageLocation.resolve(storedFilename).normalize();
            if (filePath.startsWith(this.attachmentStorageLocation)) {
                Files.deleteIfExists(filePath);
            }
        } catch (IOException ignored) {
        }
    }

    private boolean matchesAttachmentContent(byte[] content, String extension, String declaredContentType) {
        String ext = extension.toLowerCase(Locale.ROOT);
        if (ext.equals(".png")) {
            byte[] signature = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
            if (content.length < signature.length) {
                return false;
            }
            for (int i = 0; i < signature.length; i++) {
                if (content[i] != signature[i]) {
                    return false;
                }
            }
            return true;
        } else if (ext.equals(".jpg") || ext.equals(".jpeg")) {
            return content.length >= 3
                    && (content[0] & 0xff) == 0xff
                    && (content[1] & 0xff) == 0xd8
                    && (content[2] & 0xff) == 0xff;
        } else if (ext.equals(".pdf")) {
            return content.length >= 4
                    && content[0] == 0x25
                    && content[1] == 0x50
                    && content[2] == 0x44
                    && content[3] == 0x46;
        } else if (ext.equals(".docx")) {
            if (content.length < 4
                    || content[0] != 0x50
                    || content[1] != 0x4b
                    || (content[2] != 0x03 && content[2] != 0x05 && content[2] != 0x07)
                    || (content[3] != 0x04 && content[3] != 0x06 && content[3] != 0x08)) {
                return false;
            }
            try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(content))) {
                ZipEntry entry = zis.getNextEntry();
                return entry != null;
            } catch (Exception e) {
                return false;
            }
        }
        return false;
    }
}
