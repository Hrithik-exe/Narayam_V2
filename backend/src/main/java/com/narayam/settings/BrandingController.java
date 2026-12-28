package com.narayam.settings;

import com.narayam.common.ApiException;
import com.narayam.common.ErrorCode;
import java.util.Arrays;
import java.util.Optional;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Temple name and logo for the pages shown before login. Exposes nothing else. */
@RestController
@RequestMapping("/api/public/branding")
public class BrandingController {

    record Branding(String templeNameEn, String templeNameMl, boolean hasLogo) {
    }

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] RIFF = {'R', 'I', 'F', 'F'};
    private static final byte[] WEBP = {'W', 'E', 'B', 'P'};

    private final SettingsRepository settings;

    public BrandingController(SettingsRepository settings) {
        this.settings = settings;
    }

    @GetMapping
    Branding branding() {
        Settings s = current();
        return new Branding(s.getTempleNameEn(), s.getTempleNameMl(), imageType(s.getLogo()).isPresent());
    }

    /** The logo is stored in the database. Its type comes from the bytes, not from any stored label. */
    @GetMapping("/logo")
    ResponseEntity<byte[]> logo() {
        byte[] logo = current().getLogo();
        MediaType type = imageType(logo).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        return ResponseEntity.ok()
                .contentType(type)
                .cacheControl(CacheControl.noCache())
                .header("X-Content-Type-Options", "nosniff")
                .body(logo);
    }

    private Settings current() {
        return settings.findById(Settings.ID).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    /** PNG, JPEG or WebP by magic bytes; anything else, including SVG, is not served. */
    static Optional<MediaType> imageType(byte[] data) {
        if (hasAt(data, 0, PNG)) {
            return Optional.of(MediaType.IMAGE_PNG);
        }
        if (hasAt(data, 0, JPEG)) {
            return Optional.of(MediaType.IMAGE_JPEG);
        }
        if (hasAt(data, 0, RIFF) && hasAt(data, 8, WEBP)) {
            return Optional.of(new MediaType("image", "webp"));
        }
        return Optional.empty();
    }

    private static boolean hasAt(byte[] data, int offset, byte[] magic) {
        return data != null && data.length >= offset + magic.length
                && Arrays.equals(data, offset, offset + magic.length, magic, 0, magic.length);
    }
}
