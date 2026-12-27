package dev.monsterstrophies;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.entity.Player;

/** Native client dialogs: team choice, shop, guide, settings and statistics. */
public final class Dialogs {

    private static final ClickCallback.Options REUSABLE = ClickCallback.Options.builder().uses(ClickCallback.UNLIMITED_USES).lifetime(Duration.ofMinutes(15)).build();
    private static final int GUIDE_PAGES = 6;

    private final Game game;

    public Dialogs(Game game) {
        this.game = game;
    }

    private ActionButton button(Player p, Component label, Component tooltip, int width, BiConsumer<Player, DialogResponseView> action) {
        ActionButton.Builder b = ActionButton.builder(Msg.render(p, label)).width(width);
        if (tooltip != null) b.tooltip(Msg.render(p, tooltip));
        if (action != null) b.action(DialogAction.customClick((view, audience) -> {
            // Callbacks may arrive outside the main thread
            if (audience instanceof Player clicker) Bukkit.getScheduler().runTask(game.plugin, () -> {
                if (clicker.isOnline()) action.accept(clicker, view);
            });
        }, REUSABLE));
        return b.build();
    }

    private ActionButton button(Player p, Component label, Component tooltip, int width, Consumer<Player> action) {
        return button(p, label, tooltip, width, (clicker, view) -> action.accept(clicker));
    }

    private ActionButton close(Player p) {
        return button(p, Msg.t("dialog.close"), null, 150, (BiConsumer<Player, DialogResponseView>) null);
    }

    private void open(Player p, Component title, List<DialogBody> body, List<DialogInput> inputs, List<ActionButton> buttons, int columns, ActionButton exit, boolean stay) {
        Dialog dialog = Dialog.create(f -> f.empty()
            .base(DialogBase.builder(Msg.render(p, title)).body(body).inputs(inputs).pause(false)
                .afterAction(stay ? DialogBase.DialogAfterAction.NONE : DialogBase.DialogAfterAction.CLOSE).build())
            .type(DialogType.multiAction(buttons, exit, columns)));
        p.showDialog(dialog);
    }

    private DialogBody text(Player p, Component text) {
        return DialogBody.plainMessage(Msg.render(p, text), 340);
    }

    // ---- teams -----------------------------------------------------------------------------

    public void teams(Player p) {
        List<ActionButton> buttons = new ArrayList<>();
        for (Monster m : Monster.values()) {
            int n = game.online(m).size();
            Component label = Msg.face(m).append(Component.space()).append(m.team()).append(Component.text("  " + n, NamedTextColor.GRAY));
            Component tip = Msg.t("team." + m.id + ".tip");
            for (Player mate : game.online(m)) tip = tip.append(Component.newline()).append(Component.text("• " + mate.getName(), m.color));
            buttons.add(button(p, label, tip, 160, clicker -> game.choose(clicker, m)));
        }
        buttons.add(button(p, Msg.t("teams.random"), null, 160, clicker -> {
            Monster smallest = null;
            List<Monster> order = new ArrayList<>(List.of(Monster.values()));
            java.util.Collections.shuffle(order);
            for (Monster m : order) if (smallest == null || game.online(m).size() < game.online(smallest).size()) smallest = m;
            game.choose(clicker, smallest);
        }));
        buttons.add(button(p, Msg.t("bots.title"), Msg.t("bots.tip"), 160, this::bots));
        buttons.add(button(p, Msg.t("teams.none"), null, 160, clicker -> game.choose(clicker, null)));
        open(p, Msg.t("teams.title"), List.of(text(p, Msg.t("teams.body"))), List.of(), buttons, 2, close(p), false);
    }

    // ---- shop ------------------------------------------------------------------------------

    public void shop(Player p, ShopItem.Category category) {
        Fighter f = game.fighter(p);
        if (!game.running() || f == null) return;
        Component wallet = Component.empty();
        for (ShopItem.Currency c : ShopItem.Currency.values())
            wallet = wallet.append(Msg.icon(c.material)).append(Component.text(" " + Shop.count(p, c) + "    ", net.kyori.adventure.text.format.TextColor.color(c.color)));
        List<ActionButton> buttons = new ArrayList<>();
        for (ShopItem item : Shop.offers(category, f.team)) {
            boolean enough = Shop.count(p, item.currency) >= Shop.price(game, item);
            Component name = Msg.t("item." + item.id()).color(enough ? NamedTextColor.WHITE : NamedTextColor.DARK_GRAY);
            Component label = Msg.icon(item.material).append(Component.space()).append(name).append(Component.text("  ")).append(Shop.priceTag(game, item));
            buttons.add(button(p, label, Msg.t("item." + item.id() + ".lore"), 200, clicker -> {
                if (!atShop(clicker)) return;
                Shop.buy(game, clicker, item);
                shop(clicker, category);
            }));
        }
        if (buttons.size() % 2 == 1) buttons.add(button(p, Component.text(" "), null, 200, clicker -> shop(clicker, category)));
        for (ShopItem.Category c : ShopItem.Category.values()) {
            Component label = Msg.icon(c.icon).append(Component.space()).append(Msg.t("shop." + c.id()));
            buttons.add(button(p, c == category ? label.color(f.team.color) : label.color(NamedTextColor.GRAY), null, 200, clicker -> shop(clicker, c)));
        }
        open(p, Msg.t("shop.title", Msg.arg("team", f.team.team())), List.of(text(p, wallet)), List.of(), buttons, 2, leave(p), true);
    }

    /** A dialog that stays open needs an explicit way out. */
    private ActionButton leave(Player p) {
        return button(p, Msg.t("dialog.close"), null, 150, (Consumer<Player>) Player::closeDialog);
    }

    /** Guards against buying from a dialog that is still open after leaving or dying. */
    private boolean atShop(Player p) {
        Fighter f = game.fighter(p);
        boolean near = f != null && !p.isDead() && p.getLocation().distanceSquared(f.team.shop.center(game.world, 0)) < 30 * 30 && p.getLocation().getY() < 80;
        if (!near) p.closeDialog();
        return near;
    }

    // ---- guide -----------------------------------------------------------------------------

    public void guide(Player p, int page) {
        List<ActionButton> buttons = new ArrayList<>();
        if (page > 0) buttons.add(button(p, Msg.t("guide.back"), null, 150, clicker -> guide(clicker, page - 1)));
        if (page < GUIDE_PAGES - 1) buttons.add(button(p, Msg.t("guide.next"), null, 150, clicker -> guide(clicker, page + 1)));
        if (!game.running()) buttons.add(button(p, Msg.t("guide.tour"), Msg.t("guide.tour_tip"), 150, clicker -> game.lobby.tour(clicker)));
        open(p, Msg.t("guide.title", Msg.arg("page", page + 1), Msg.arg("pages", GUIDE_PAGES)),
            List.of(text(p, Msg.t("guide.page" + (page + 1)))), List.of(), buttons, 3, close(p), false);
    }

    // ---- statistics ------------------------------------------------------------------------

    public void stats(Player p) {
        Component body = Msg.face(p).append(Component.text(" " + p.getName(), NamedTextColor.WHITE)).append(Component.newline()).append(Component.newline())
            .append(Msg.t("stats.body", Msg.arg("games", Game.stat(p, "games", 0)), Msg.arg("wins", Game.stat(p, "wins", 0)),
                Msg.arg("trophies", Game.stat(p, "trophies", 0)), Msg.arg("kills", Game.stat(p, "kills", 0))));
        open(p, Msg.t("stats.title"), List.of(text(p, body)), List.of(), List.of(button(p, Msg.t("guide.open"), null, 150, clicker -> guide(clicker, 0))), 1, close(p), false);
    }

    // ---- computer opponents ----------------------------------------------------------------

    public void bots(Player p) {
        List<SingleOptionDialogInput.OptionEntry> levels = new ArrayList<>();
        for (Bots.Level l : Bots.Level.values()) levels.add(SingleOptionDialogInput.OptionEntry.create(l.id(), Msg.render(p, Msg.t("bots." + l.id())), l == game.bots.level()));
        List<DialogInput> inputs = List.of(
            DialogInput.singleOption("level", Msg.render(p, Msg.t("settings.difficulty")), levels).build(),
            DialogInput.numberRange("teams", Msg.render(p, Msg.t("bots.teams")), 1, 3).step(1f).initial((float) Math.max(1, game.bots.teams())).build(),
            DialogInput.numberRange("count", Msg.render(p, Msg.t("bots.count")), 1, 3).step(1f).initial((float) game.bots.perTeam()).build(),
            DialogInput.bool("fill", Msg.render(p, Msg.t("bots.fill"))).initial(game.bots.fill()).build());
        ActionButton start = button(p, Msg.t("bots.start"), null, 150, (clicker, view) -> {
            Bots.Level level = Bots.Level.NORMAL;
            for (Bots.Level l : Bots.Level.values()) if (l.id().equals(view.getText("level"))) level = l;
            Float teams = view.getFloat("teams"), count = view.getFloat("count");
            game.practice(clicker, teams == null ? 1 : Math.round(teams), count == null ? 1 : Math.round(count), !Boolean.FALSE.equals(view.getBoolean("fill")), level);
        });
        ActionButton off = button(p, Msg.t("bots.remove"), null, 150, clicker -> game.practice(clicker, 0, 1, true, game.bots.level()));
        open(p, Msg.t("bots.title"), List.of(text(p, Msg.t("bots.body"))), inputs, game.bots.teams() > 0 ? List.of(start, off) : List.of(start), 2, close(p), false);
    }

    // ---- settings --------------------------------------------------------------------------

    public void settings(Player p) {
        Settings s = game.settings;
        List<SingleOptionDialogInput.OptionEntry> levels = new ArrayList<>();
        for (Difficulty d : List.of(Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD))
            levels.add(SingleOptionDialogInput.OptionEntry.create(d.name().toLowerCase(Locale.ROOT), Component.translatable(d.translationKey()), d == s.difficulty()));
        List<DialogInput> inputs = List.of(
            DialogInput.singleOption("difficulty", Msg.render(p, Msg.t("settings.difficulty")), levels).build(),
            toggle(p, "regeneration", s.regeneration()), toggle(p, "start_resistance", s.startResistance()), toggle(p, "lose_beheader", s.loseBeheader()),
            toggle(p, "late_phase", s.latePhase()), toggle(p, "night", s.night()), toggle(p, "chase", s.chase()), toggle(p, "home_raids", s.homeRaids()), toggle(p, "events", s.events()), toggle(p, "carrier_glow", s.carrierGlow()), toggle(p, "short_game", s.shortGame()),
            DialogInput.numberRange("time_limit", Msg.render(p, Msg.t("settings.time_limit")), 0, 120).step(10f).initial((float) s.timeLimit()).build());
        ActionButton save = button(p, Msg.t("settings.save"), null, 150, (clicker, view) -> {
            if (!clicker.hasPermission("monsterstrophies.admin")) return;
            var c = game.plugin.getConfig();
            c.set("settings.difficulty", String.valueOf(view.getText("difficulty")).toUpperCase(Locale.ROOT));
            for (String key : List.of("regeneration", "start_resistance", "lose_beheader", "late_phase", "night", "chase", "home_raids", "events", "carrier_glow", "short_game"))
                c.set("settings." + key.replace('_', '-'), Boolean.TRUE.equals(view.getBoolean(key)));
            Float limit = view.getFloat("time_limit");
            c.set("settings.time-limit-minutes", limit == null ? 0 : Math.round(limit));
            game.plugin.saveConfig();
            game.reloadSettings();
            game.ui.refresh();
            clicker.sendMessage(Msg.t("settings.saved"));
        });
        open(p, Msg.t("settings.title"), List.of(), inputs, List.of(save), 1, close(p), false);
    }

    private DialogInput toggle(Player p, String key, boolean value) {
        return DialogInput.bool(key, Msg.render(p, Msg.t("settings." + key))).initial(value).build();
    }
}
