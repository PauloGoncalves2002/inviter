package io.github.paulogoncalves2002.inviter;

import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public final class InviterPlugin extends JavaPlugin {

    private static final String DEFAULT_NAME_PATTERN = "[A-Za-z0-9_]{3,16}";
    private static final String DEFAULT_DATE_FORMAT = "yyyy-MM-dd HH:mm";

    private InviteStore store;
    private Messages messages;
    private Pattern namePattern;
    private DateTimeFormatter dateFormat;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        store = new InviteStore(getDataFolder().toPath(), getLogger());
        try {
            store.load();
        } catch (IOException e) {
            // Going on without the log would overwrite it at the next invite.
            getLogger().log(Level.SEVERE, "Could not read the invites, so the plugin is off", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (!getServer().hasWhitelist()) {
            getLogger().warning("The whitelist is off, so anyone can join without an invite. Turn it on with: /whitelist on");
        }
    }

    private void loadSettings() {
        messages = new Messages(this, getConfig().getString("language", "en"));
        try {
            namePattern = Pattern.compile(getConfig().getString("name-pattern", DEFAULT_NAME_PATTERN));
        } catch (PatternSyntaxException e) {
            getLogger().warning("name-pattern is not valid, using the default: " + e.getMessage());
            namePattern = Pattern.compile(DEFAULT_NAME_PATTERN);
        }
        String zone = getConfig().getString("time-zone", "system");
        try {
            dateFormat = DateTimeFormatter.ofPattern(getConfig().getString("date-format", DEFAULT_DATE_FORMAT))
                    .withZone(zone.equalsIgnoreCase("system") ? ZoneId.systemDefault() : ZoneId.of(zone));
            dateFormat.format(Instant.now());
        } catch (IllegalArgumentException | DateTimeException e) {
            getLogger().warning("date-format or time-zone is not valid, using the default: " + e.getMessage());
            dateFormat = DateTimeFormatter.ofPattern(DEFAULT_DATE_FORMAT).withZone(ZoneId.systemDefault());
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equals("invitecheck")) {
            if (args.length == 1) {
                check(sender, args[0]);
            } else {
                messages.send(sender, "usage-check");
            }
            return true;
        }
        String action = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (action.equals("check") && args.length == 2) {
            check(sender, args[1]);
        } else if (action.equals("tree") && args.length <= 2) {
            tree(sender, args.length == 2 ? args[1] : null);
        } else if (action.equals("reload") && args.length == 1) {
            reload(sender);
        } else if (args.length == 1 && !action.equals("check")) {
            invite(sender, args[0]);
        } else {
            messages.send(sender, "usage");
        }
        return true;
    }

    private boolean denied(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) {
            return false;
        }
        messages.send(sender, "no-permission");
        return true;
    }

    private void invite(CommandSender sender, String name) {
        if (denied(sender, "inviter.invite")) {
            return;
        }
        if (!namePattern.matcher(name).matches()) {
            messages.send(sender, "invalid-name", "player", name);
            return;
        }
        // Looking up the account can ask Mojang's servers, which must not freeze the game.
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            OfflinePlayer player;
            try {
                player = getServer().getOfflinePlayer(name);
            } catch (RuntimeException e) {
                getLogger().log(Level.SEVERE, "Could not look up " + name, e);
                messages.send(sender, "error", "player", name);
                return;
            }
            if (isEnabled()) {
                getServer().getScheduler().runTask(this, () -> whitelist(sender, name, player));
            }
        });
    }

    private void whitelist(CommandSender sender, String typedName, OfflinePlayer player) {
        boolean onlineMode = getServer().getOnlineMode();
        // With online mode on, a name-based (version 3) id means that no such account was found.
        if (onlineMode && player.getUniqueId().version() == 3) {
            messages.send(sender, "unknown-account", "player", typedName);
            return;
        }
        String name = player.getName() == null ? typedName : player.getName();
        if (player.isWhitelisted()) {
            messages.send(sender, "already-whitelisted", "player", name);
            return;
        }
        player.setWhitelisted(true);
        String inviterId = sender instanceof Player inviter ? inviter.getUniqueId().toString() : null;
        getLogger().info(sender.getName() + " invited " + name);
        try {
            store.add(new Invite(name, player.getUniqueId().toString(), sender.getName(), inviterId,
                    Instant.now().toString()));
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not save the invite of " + name, e);
            messages.send(sender, "save-error", "player", name);
            return;
        }
        messages.send(sender, "invited", "player", name);
        if (!onlineMode) {
            messages.send(sender, "exact-name", "player", name);
        }
    }

    private void check(CommandSender sender, String name) {
        if (denied(sender, "inviter.check")) {
            return;
        }
        List<Invite> found = store.find(name);
        if (found.isEmpty()) {
            messages.send(sender, "check-none", "player", name);
        }
        for (Invite invite : found) {
            messages.send(sender, "check", "player", invite.player(), "inviter", invite.inviter(),
                    "date", date(invite));
        }
    }

    private void tree(CommandSender sender, String name) {
        if (denied(sender, "inviter.tree")) {
            return;
        }
        List<InviteTree.Line> lines = name == null
                ? InviteTree.all(store.all()) : InviteTree.below(store.all(), name);
        if (lines.isEmpty()) {
            messages.send(sender, name == null ? "tree-empty" : "check-none", "player", name == null ? "" : name);
            return;
        }
        messages.send(sender, "tree-title");
        for (InviteTree.Line line : lines) {
            if (line.invite() == null) {
                messages.send(sender, "tree-root", "player", line.player());
            } else {
                messages.send(sender, "tree-line", "branch", line.branch(), "player", line.player(),
                        "date", date(line.invite()));
            }
        }
    }

    private void reload(CommandSender sender) {
        if (denied(sender, "inviter.reload")) {
            return;
        }
        reloadConfig();
        loadSettings();
        messages.send(sender, "reloaded");
    }

    private String date(Invite invite) {
        try {
            return invite.time() == null ? "?" : dateFormat.format(Instant.parse(invite.time()));
        } catch (DateTimeException e) {
            return invite.time();
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        boolean invite = command.getName().equals("invite");
        if (invite && args.length == 1) {
            for (String action : List.of("check", "tree", "reload")) {
                if (sender.hasPermission("inviter." + action)) {
                    options.add(action);
                }
            }
        } else if (args.length == (invite ? 2 : 1)) {
            String action = invite ? args[0].toLowerCase(Locale.ROOT) : "check";
            if ((action.equals("check") || action.equals("tree")) && sender.hasPermission("inviter." + action)) {
                store.all().forEach(entry -> options.add(entry.player()));
            }
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.toLowerCase(Locale.ROOT).startsWith(typed));
        return options;
    }
}
