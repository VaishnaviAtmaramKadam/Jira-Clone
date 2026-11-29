package com.example.jira.service;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

class FileStorageServiceTest {

    private Path tempDir;
    private FileStorageService fileStorageService;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("jira-test-uploads");
        fileStorageService = new FileStorageService(tempDir.toString());
    }

    @AfterEach
    void tearDown() throws IOException {
        if (tempDir != null && Files.exists(tempDir)) {
            Files.walk(tempDir)
                    .sorted(Comparator.reverseOrder())
                    .map(Path::toFile)
                    .forEach(File::delete);
        }
    }

    @Test
    void testSaveAvatar_Success() throws IOException {
        ByteArrayOutputStream image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", image);
        MockMultipartFile file = new MockMultipartFile(
                "file", "../../avatar.png", "image/png", image.toByteArray()
        );

        String resultUrl = fileStorageService.saveAvatar("user-123", file);

        assertNotNull(resultUrl);
        assertTrue(resultUrl.startsWith("/api/uploads/avatars/avatar-user-123-"));
        assertTrue(resultUrl.endsWith(".png"));

        String filename = resultUrl.substring("/api/uploads/avatars/".length());
        Resource loaded = fileStorageService.loadAvatar(filename);
        assertTrue(loaded.exists());
    }

    @Test
    void testSaveAvatar_EmptyFile_Throws() {
        MockMultipartFile emptyFile = new MockMultipartFile(
                "file", "empty.png", "image/png", new byte[0]
        );

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> fileStorageService.saveAvatar("user-1", emptyFile));
        assertEquals("Please select an image file to upload", ex.getMessage());
    }

    @Test
    void testSaveAvatar_TooLarge_Throws() {
        byte[] largeBytes = new byte[6 * 1024 * 1024]; // 6 MB
        MockMultipartFile largeFile = new MockMultipartFile(
                "file", "large.png", "image/png", largeBytes
        );

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> fileStorageService.saveAvatar("user-1", largeFile));
        assertTrue(ex.getMessage().contains("5 MB"));
    }

    @Test
    void testSaveAvatar_RejectsSpoofedContentAndMimeMismatch() {
        MockMultipartFile spoofedImage = new MockMultipartFile(
                "file", "avatar.png", "image/png", "fake-image-bytes".getBytes());
        MockMultipartFile mismatchedMime = new MockMultipartFile(
                "file", "avatar.png", "image/jpeg", "fake-image-bytes".getBytes());

        assertThrows(IllegalArgumentException.class,
                () -> fileStorageService.saveAvatar("user-1", spoofedImage));
        assertThrows(IllegalArgumentException.class,
                () -> fileStorageService.saveAvatar("user-1", mismatchedMime));
    }

    @Test
    void testSaveAvatar_InvalidExtension_Throws() {
        MockMultipartFile scriptFile = new MockMultipartFile(
                "file", "malicious.sh", "text/x-shellscript", "echo hi".getBytes()
        );

        assertThrows(IllegalArgumentException.class,
                () -> fileStorageService.saveAvatar("user-1", scriptFile));
    }

    @Test
    void testLoadAvatar_PathTraversal_Throws() {
        assertThrows(IllegalArgumentException.class,
                () -> fileStorageService.loadAvatar("../../etc/passwd"));
    }
}
