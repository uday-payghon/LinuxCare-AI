package ai.linuxcare;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties("linuxcare")
@Validated
record LinuxCareProperties(
        @NotBlank String agentUrl,
        @NotBlank @Size(min = 24) @Pattern(regexp = "[ -~]+") String agentToken,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9._-]+") String username,
        @NotBlank @Size(min = 16) @Pattern(regexp = "[ -~]+") String password,
        @Min(1000) long sampleMillis,
        boolean samplingEnabled,
        String aiProvider,
        String aiUrl,
        String aiKey,
        String aiModel) {

    static boolean isLoopback(URI uri) {
        return "127.0.0.1".equals(uri.getHost()) || "[::1]".equals(uri.getHost());
    }
}
