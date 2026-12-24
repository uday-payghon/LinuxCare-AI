package ai.linuxcare;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(LinuxCareProperties.class)
public class LinuxCareApplication {
    public static void main(String[] args) {
        SpringApplication.run(LinuxCareApplication.class, args);
    }
}
