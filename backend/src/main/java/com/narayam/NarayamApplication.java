package com.narayam;

import com.narayam.config.DataDirectory;
import com.narayam.config.InstanceLock;
import java.io.IOException;
import java.nio.file.Path;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class NarayamApplication {

    /** Held for the whole life of the process; the OS releases it on exit. */
    @SuppressWarnings("unused")
    private static InstanceLock instanceLock;

    public static void main(String[] args) throws IOException {
        Path dataDir = DataDirectory.prepare(System.getenv(), System.getProperty("user.home"));
        instanceLock = InstanceLock.acquire(dataDir);
        System.setProperty("narayam.data-dir", dataDir.toString());
        SpringApplication.run(NarayamApplication.class, args);
    }
}
