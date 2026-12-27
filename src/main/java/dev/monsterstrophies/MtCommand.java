package dev.monsterstrophies;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import java.util.function.Consumer;
import org.bukkit.entity.Player;

/** /mt: everything the lobby items do, plus match control for operators. */
public final class MtCommand {

    public static LiteralCommandNode<CommandSourceStack> build(Game game, Dialogs dialogs) {
        LiteralArgumentBuilder<CommandSourceStack> join = Commands.literal("join");
        for (Monster m : Monster.values()) join.then(player(m.id, p -> game.choose(p, m)));
        return Commands.literal("mt").executes(player(p -> dialogs.guide(p, 0)))
            .then(join)
            .then(player("leave", p -> game.choose(p, null)))
            .then(player("ready", game::toggleReady))
            .then(player("teams", dialogs::teams))
            .then(player("guide", p -> dialogs.guide(p, 0)))
            .then(player("tour", game.lobby::tour))
            .then(player("stats", dialogs::stats))
            .then(bots(game, dialogs))
            .then(admin("settings").executes(player(dialogs::settings)))
            .then(admin("start").executes(c -> answer(c.getSource(), game.start())))
            .then(event(game))
            .then(admin("stop").executes(c -> {
                game.toLobby();
                return answer(c.getSource(), true);
            }))
            .then(admin("skip").then(Commands.argument("seconds", IntegerArgumentType.integer(1, 7200)).executes(c -> {
                game.skip(IntegerArgumentType.getInteger(c, "seconds") * 20L);
                return answer(c.getSource(), true);
            })))
            .build();
    }

    /** Starts one of the events right away. */
    private static LiteralArgumentBuilder<CommandSourceStack> event(Game game) {
        var event = admin("event");
        for (Events.Kind kind : Events.Kind.values()) event.then(Commands.literal(kind.id()).executes(c -> answer(c.getSource(), game.running() && game.events.begin(kind))));
        return event;
    }

    /** /mt bots [teams] [level] [players per team] [solo]: own team is filled up unless "solo" is given */
    private static LiteralArgumentBuilder<CommandSourceStack> bots(Game game, Dialogs dialogs) {
        var teams = Commands.argument("teams", IntegerArgumentType.integer(0, 3)).executes(practice(game, Bots.Level.NORMAL, false, true));
        for (Bots.Level level : Bots.Level.values()) teams.then(Commands.literal(level.id()).executes(practice(game, level, false, true))
            .then(Commands.argument("count", IntegerArgumentType.integer(1, 3)).executes(practice(game, level, true, true)).then(Commands.literal("solo").executes(practice(game, level, true, false)))));
        return player("bots", dialogs::bots).then(teams).then(admin("arm").executes(c -> {
            game.bots.all().forEach(Bot::arm);
            return answer(c.getSource(), !game.bots.all().isEmpty());
        })).then(admin("status").executes(c -> {
            c.getSource().getSender().sendPlainMessage("Match time " + Msg.clock(game.tick() / 20));
            game.bots.all().forEach(b -> c.getSource().getSender().sendPlainMessage(b.status()));
            return Command.SINGLE_SUCCESS;
        }));
    }

    private static Command<CommandSourceStack> practice(Game game, Bots.Level level, boolean count, boolean fill) {
        return c -> {
            if (!(c.getSource().getExecutor() instanceof Player p)) return 0;
            game.practice(p, IntegerArgumentType.getInteger(c, "teams"), count ? IntegerArgumentType.getInteger(c, "count") : 1, fill, level);
            return Command.SINGLE_SUCCESS;
        };
    }

    private static int answer(CommandSourceStack source, boolean ok) {
        source.getSender().sendMessage(Msg.t(ok ? "command.done" : "command.impossible"));
        return ok ? Command.SINGLE_SUCCESS : 0;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> admin(String name) {
        return Commands.literal(name).requires(s -> s.getSender().hasPermission("monsterstrophies.admin"));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> player(String name, Consumer<Player> action) {
        return Commands.literal(name).executes(player(action));
    }

    private static Command<CommandSourceStack> player(Consumer<Player> action) {
        return c -> {
            if (!(c.getSource().getExecutor() instanceof Player p)) return 0;
            action.accept(p);
            return Command.SINGLE_SUCCESS;
        };
    }

    private MtCommand() {}
}
