package it.energymonitor.backend.service;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import java.time.Duration;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Generatore di testo con l'SDK Java ufficiale di Anthropic. Il client viene creato una sola
 * volta e solo se la chiave è configurata; con la chiave vuota il servizio resta disattivato.
 * La chiave non viene mai conservata in campi stampabili né scritta nei log.
 */
@Component
public class AnthropicTextGenerator implements AiTextGenerator {

	private static final long MAX_TOKENS = 1024L;
	/** Nessun nuovo tentativo: la pagina non deve restare in attesa oltre il timeout. */
	private static final int MAX_RETRIES = 0;

	private final AnthropicClient client;
	private final String model;

	public AnthropicTextGenerator(
			@Value("${energymonitor.ai.api-key:}") String apiKey,
			@Value("${energymonitor.ai.model}") String model,
			@Value("${energymonitor.ai.timeout-seconds}") long timeoutSeconds) {
		this.model = model;
		this.client = apiKey == null || apiKey.isBlank()
				? null
				: AnthropicOkHttpClient.builder()
						.apiKey(apiKey.trim())
						.timeout(Duration.ofSeconds(timeoutSeconds))
						.maxRetries(MAX_RETRIES)
						.build();
	}

	@Override
	public boolean isEnabled() {
		return client != null;
	}

	@Override
	public String model() {
		return model;
	}

	@Override
	public Optional<String> generate(String systemPrompt, String userPrompt) {
		if (client == null) {
			return Optional.empty();
		}
		MessageCreateParams params = MessageCreateParams.builder()
				.model(model)
				.maxTokens(MAX_TOKENS)
				.outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
				.system(systemPrompt)
				.addUserMessage(userPrompt)
				.build();
		Message response = client.messages().create(params);
		if (response.stopReason().filter(StopReason.REFUSAL::equals).isPresent()) {
			return Optional.empty();
		}
		String text = response.content().stream()
				.flatMap(block -> block.text().stream())
				.map(textBlock -> textBlock.text())
				.collect(Collectors.joining("\n"))
				.trim();
		return text.isEmpty() ? Optional.empty() : Optional.of(text);
	}
}
