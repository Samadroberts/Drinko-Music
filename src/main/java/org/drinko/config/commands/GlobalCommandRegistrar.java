package org.drinko.config.commands;

import discord4j.common.JacksonResources;
import discord4j.discordjson.json.ApplicationCommandRequest;
import discord4j.rest.RestClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.drinko.commands.SlashCommand;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.ArrayList;
import java.time.Duration;
import org.drinko.service.ServerAvailability;
import reactor.core.publisher.Flux;
import reactor.util.retry.Retry;

@Component
@RequiredArgsConstructor
@Slf4j
public class GlobalCommandRegistrar implements ApplicationRunner {
    private final RestClient client;
    private final ServerAvailability server;
    private final List<SlashCommand> enabledCommands;
    @Value("${DISCORD_GUILD_ID:0}")
    private long guildId;

    @Override
    public void run(ApplicationArguments args) throws IOException {
        var mapper = JacksonResources.create().getObjectMapper();
        var service = client.getApplicationService();
        List<ApplicationCommandRequest> requests = new ArrayList<>();
        // Upsert only Drinko commands. Preserve unrelated commands on the application.
        for (SlashCommand command : enabledCommands) {
            var resource = new ClassPathResource("commands/" + command.getName() + ".json");
            try (var input = resource.getInputStream()) {
                requests.add(mapper.readValue(input, ApplicationCommandRequest.class));
            }
        }
        if (guildId != 0) log.info("Waiting for access to guild {}", guildId);
        server.ready().then(client.getApplicationId())
                .flatMapMany(id -> Flux.fromIterable(requests).concatMap(request ->
                        guildId == 0 ? service.createGlobalApplicationCommand(id, request)
                                : service.createGuildApplicationCommand(id, guildId, request)))
                .retryWhen(Retry.backoff(4, Duration.ofSeconds(2)))
                .count()
                .subscribe(count -> log.info("Registered {} commands for guild {}", count, guildId),
                        error -> log.error("Command registration failed for guild {}", guildId, error));
    }
}
