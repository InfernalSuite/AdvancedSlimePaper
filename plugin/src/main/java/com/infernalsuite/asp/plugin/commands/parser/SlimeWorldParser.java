package com.infernalsuite.asp.plugin.commands.parser;

import com.infernalsuite.asp.api.AdvancedSlimePaperAPI;
import com.infernalsuite.asp.api.world.SlimeWorld;
import com.infernalsuite.asp.plugin.commands.SlimeCommand;
import com.infernalsuite.asp.plugin.commands.exception.MessageCommandException;
import com.infernalsuite.asp.plugin.commands.parser.suggestion.SuggestionUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.NamespacedKey;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.incendo.cloud.context.CommandContext;
import org.incendo.cloud.context.CommandInput;
import org.incendo.cloud.paper.util.sender.Source;
import org.incendo.cloud.parser.ArgumentParseResult;
import org.incendo.cloud.parser.ArgumentParser;
import org.incendo.cloud.parser.MappedArgumentParser;
import org.incendo.cloud.parser.standard.StringParser;
import org.incendo.cloud.suggestion.Suggestion;
import org.incendo.cloud.suggestion.SuggestionProvider;

import java.util.concurrent.CompletableFuture;

public class SlimeWorldParser implements MappedArgumentParser<Source, String, SlimeWorld> {

    private final StringParser<Source> stringParser = new StringParser<>(StringParser.StringMode.QUOTED);

    @Override
    public @NonNull ArgumentParseResult<@NonNull SlimeWorld> parse(@NonNull CommandContext<@NonNull Source> commandContext, @NonNull CommandInput commandInput) {
        return stringParser.parse(commandContext, commandInput).flatMapSuccess(input -> {
            SlimeWorld loaded = AdvancedSlimePaperAPI.instance().getLoadedWorld(input);
            if (loaded == null) {
                NamespacedKey key = NamespacedKey.fromString(input);
                if (key != null) {
                    loaded = AdvancedSlimePaperAPI.instance().getLoadedWorld(key);
                }
            }

            if (loaded == null) {
                return ArgumentParseResult.failure(new MessageCommandException(SlimeCommand.COMMAND_PREFIX.append(
                        Component.text("World " + input + " is not loaded!").color(NamedTextColor.RED)
                )));
            }
            return ArgumentParseResult.success(loaded);
        });
    }

    @Override
    public @NonNull SuggestionProvider<Source> suggestionProvider() {
        return (context, input) -> CompletableFuture.supplyAsync(() ->
                AdvancedSlimePaperAPI.instance().getLoadedWorlds()
                        .stream()
                        .map(SlimeWorld::getName)
                        .map(SuggestionUtil::quoteIfNeeded)
                        .map(Suggestion::suggestion)
                        .toList()
        );
    }

    @Override
    public @NonNull ArgumentParser<Source, String> baseParser() {
        return stringParser;
    }
}
