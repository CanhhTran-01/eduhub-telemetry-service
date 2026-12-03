package com.eduhub.telemetry.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eduhub.telemetry.dto.AppProfileResponse;
import com.eduhub.telemetry.dto.UpdateAppProfileRequest;
import com.eduhub.telemetry.exception.AppException;
import com.eduhub.telemetry.service.AppProfileService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:app_profile_test;DB_CLOSE_DELAY=-1")
class AppProfileServiceTests {
    @Autowired
    private AppProfileService profileService;

    @Test
    void savesProfileAndAvatarToDatabase() throws IOException {
        String avatar = pngDataUrl();
        UpdateAppProfileRequest request = new UpdateAppProfileRequest("Minh", "Nguyễn Minh", avatar);

        AppProfileResponse saved = profileService.updateProfile(request);

        assertEquals("Minh", saved.nickname());
        assertEquals("Nguyễn Minh", saved.fullName());
        assertEquals(avatar, saved.avatar());
        assertEquals(saved, profileService.getProfile());
    }

    @Test
    void rejectsUnsupportedAvatarData() {
        UpdateAppProfileRequest request =
                new UpdateAppProfileRequest("Minh", "Nguyễn Minh", "data:image/svg+xml;base64,PHN2Zy8+");

        AppException error = assertThrows(AppException.class, () -> profileService.updateProfile(request));

        assertNotNull(error.getErrors());
        assertTrue(error.getErrors().stream()
                .anyMatch(fieldError -> fieldError.field().equals("avatar")));
    }

    private String pngDataUrl() throws IOException {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(output.toByteArray());
    }
}
