package com.sibcraft.creeperborn;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;

final class CommandChecks {
    private CommandChecks() {}

    // A parsing or permission failure has no command result.
    static int execute(MinecraftServer server, CommandSourceStack source, String command) {
        var result = new AtomicInteger(Integer.MIN_VALUE);
        server.getCommands().performPrefixedCommand(source.withCallback((success, value) -> result.set(value)), command);
        return result.get();
    }
}
