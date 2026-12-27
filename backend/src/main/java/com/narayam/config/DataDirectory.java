package com.narayam.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Locates and creates the external data directory. */
public final class DataDirectory {

    private DataDirectory() {
    }

    public static Path prepare(Map<String, String> env, String userHome) throws IOException {
        Path dir = resolve(env, userHome);
        Files.createDirectories(dir);
        return dir;
    }

    public static Path resolve(Map<String, String> env, String userHome) {
        String override = env.get("NARAYAM_DATA_DIR");
        String localAppData = env.get("LOCALAPPDATA");
        Path dir;
        if (override != null && !override.isBlank()) {
            dir = Path.of(override);
        } else if (localAppData != null && !localAppData.isBlank()) {
            dir = Path.of(localAppData, "Narayam");
        } else {
            dir = Path.of(userHome, ".narayam");
        }
        dir = dir.toAbsolutePath().normalize();
        for (String key : List.of("ProgramFiles", "ProgramFiles(x86)", "ProgramW6432")) {
            String programFiles = env.get(key);
            if (programFiles != null && !programFiles.isBlank() && dir.startsWith(Path.of(programFiles))) {
                throw new IllegalStateException("DATA_DIR_IN_PROGRAM_FILES: " + dir);
            }
        }
        return dir;
    }
}
