package ai.linuxcare;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
class Troubleshooting {
    record Answer(String mode, String text, List<String> sources) {}

    private final TrustedGuides guides;
    private final ActivityRepository activities;
    private final Optional<AiProvider> provider;

    Troubleshooting(TrustedGuides guides, ActivityRepository activities, LinuxCareProperties properties,
                    RestClient.Builder builder) {
        this.guides = guides;
        this.activities = activities;
        provider = AiProvider.create(properties, builder);
    }

    boolean providerConfigured() {
        return provider.isPresent();
    }

    Answer ask(String question, boolean useProvider) {
        var matches = guides.retrieve(question);
        var sources = matches.stream().map(TrustedGuides.Guide::name).toList();
        String mode = "offline";
        String text = String.join("\n\n", matches.stream().map(TrustedGuides.Guide::text).toList());
        if (useProvider && provider.isPresent()) {
            Optional<String> remote;
            try {
                remote = provider.get().answer(question, matches);
            } catch (RestClientException exception) {
                remote = Optional.empty();
            }
            if (remote.isPresent()) {
                mode = "provider";
                text = remote.get();
            } else {
                mode = "fallback";
            }
        }
        activities.save(new ActivityEvent("assistant", "Troubleshooting guidance requested (" + mode + ")"));
        return new Answer(mode, text, sources);
    }
}
