package com.example.foodbuddy;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.system.ApplicationHome;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

@SpringBootApplication
public class FoodBuddyApplication {

    public static void main(String[] args) {
        Path applicationDirectory = new ApplicationHome(FoodBuddyApplication.class).getDir().toPath().toAbsolutePath();
        SpringApplication application = new SpringApplication(FoodBuddyApplication.class);
        application.setDefaultProperties(Map.of("foodbuddy.data-directory", dataDirectory(applicationDirectory).toString()));
        application.run(args);
    }

    private static Path dataDirectory(Path applicationDirectory) {
        // Maven launches from target/classes or a JAR in target. Both use the repository's data directory.
        Path buildDirectory = applicationDirectory.endsWith("target/classes") ? applicationDirectory.getParent() : applicationDirectory;
        if (buildDirectory.endsWith("target")) {
            Path projectDirectory = buildDirectory.getParent();
            if (projectDirectory != null && Files.isRegularFile(projectDirectory.resolve("pom.xml"))
                    && Files.isRegularFile(projectDirectory.resolve("mvnw.cmd"))) {
                return projectDirectory.resolve("data");
            }
        }
        return applicationDirectory.resolve("data");
    }
}
