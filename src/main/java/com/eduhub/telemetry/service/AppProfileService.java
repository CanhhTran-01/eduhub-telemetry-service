package com.eduhub.telemetry.service;

import com.eduhub.telemetry.dto.AppProfileResponse;
import com.eduhub.telemetry.dto.UpdateAppProfileRequest;
import com.eduhub.telemetry.entity.AppProfile;
import com.eduhub.telemetry.exception.AppException;
import com.eduhub.telemetry.exception.ErrorCode;
import com.eduhub.telemetry.repository.AppProfileRepository;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Iterator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AppProfileService {
    private static final long PROFILE_ID = 1L;
    private static final int MAX_AVATAR_BYTES = 1_048_576;
    private static final int MAX_AVATAR_DIMENSION = 1024;
    private static final Pattern AVATAR_DATA_URL =
            Pattern.compile("^data:(image/png|image/jpeg|image/gif);base64,([A-Za-z0-9+/]*={0,2})$");

    private final AppProfileRepository repository;

    private record Avatar(byte[] data, String contentType) {}

    @Transactional(readOnly = true)
    public AppProfileResponse getProfile() {
        return repository
                .findById(PROFILE_ID)
                .map(this::toResponse)
                .orElseGet(() -> new AppProfileResponse("", "", null));
    }

    @Transactional
    public AppProfileResponse updateProfile(UpdateAppProfileRequest request) {
        AppProfile profile = repository.findById(PROFILE_ID).orElseGet(this::newProfile);
        profile.setNickname(request.nickname().trim());
        profile.setFullName(request.fullName().trim());

        if (request.avatar() == null || request.avatar().isBlank()) {
            profile.setAvatarData(null);
            profile.setAvatarContentType(null);
        } else {
            Avatar avatar = decodeAvatar(request.avatar());
            profile.setAvatarData(avatar.data());
            profile.setAvatarContentType(avatar.contentType());
        }

        return toResponse(repository.save(profile));
    }

    private AppProfile newProfile() {
        AppProfile profile = new AppProfile();
        profile.setId(PROFILE_ID);
        profile.setNickname("");
        profile.setFullName("");
        return profile;
    }

    private AppProfileResponse toResponse(AppProfile profile) {
        String avatar = profile.getAvatarData() == null
                ? null
                : "data:" + profile.getAvatarContentType() + ";base64,"
                        + Base64.getEncoder().encodeToString(profile.getAvatarData());
        return new AppProfileResponse(profile.getNickname(), profile.getFullName(), avatar);
    }

    private Avatar decodeAvatar(String value) {
        Matcher matcher = AVATAR_DATA_URL.matcher(value);
        if (!matcher.matches()) throw invalidAvatar();
        String contentType = value.substring("data:".length(), value.indexOf(';'));
        byte[] data;
        try {
            data = Base64.getDecoder().decode(matcher.group(2));
        } catch (IllegalArgumentException e) {
            throw invalidAvatar();
        }
        if (data.length == 0 || data.length > MAX_AVATAR_BYTES || !isValidImage(data, contentType)) {
            throw invalidAvatar();
        }
        return new Avatar(data, contentType);
    }

    private boolean isValidImage(byte[] data, String contentType) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            if (input == null) return false;
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return false;
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                String format = reader.getFormatName();
                boolean supportedFormat =
                        switch (contentType) {
                            case "image/png" -> format.equalsIgnoreCase("png");
                            case "image/jpeg" -> format.equalsIgnoreCase("jpeg") || format.equalsIgnoreCase("jpg");
                            case "image/gif" -> format.equalsIgnoreCase("gif");
                            default -> false;
                        };
                boolean validDimensions =
                        width > 0 && height > 0 && width <= MAX_AVATAR_DIMENSION && height <= MAX_AVATAR_DIMENSION;
                return supportedFormat && validDimensions && reader.read(0) != null;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private AppException invalidAvatar() {
        return new AppException(
                ErrorCode.INVALID_REQUEST,
                List.of(new AppException.FieldError(
                        "avatar",
                        "Tải lên ảnh PNG, JPEG hoặc GIF có dung lượng tối đa 1 MB và kích thước 1024x1024.")));
    }
}
