package io.github.paulogoncalves2002.inviter;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** The texts shown to players, from lang/&lt;language&gt;.yml. */
final class Messages {

    private static final String[] BUNDLED = {"en", "pt"};

    private final YamlConfiguration texts;

    Messages(JavaPlugin plugin, String language) {
        for (String bundled : BUNDLED) {
            if (!new File(plugin.getDataFolder(), "lang/" + bundled + ".yml").exists()) {
                plugin.saveResource("lang/" + bundled + ".yml", false);
            }
        }
        File file = new File(plugin.getDataFolder(), "lang/" + language + ".yml");
        if (!file.exists()) {
            plugin.getLogger().warning("There is no lang/" + language + ".yml, so English is used.");
            file = new File(plugin.getDataFolder(), "lang/en.yml");
        }
        texts = YamlConfiguration.loadConfiguration(file);
        texts.setDefaults(bundled(plugin, language));
    }

    /** Fills in texts that an older or edited file does not have. */
    private static YamlConfiguration bundled(JavaPlugin plugin, String language) {
        InputStream stream = plugin.getResource("lang/" + language + ".yml");
        if (stream == null) {
            stream = plugin.getResource("lang/en.yml");
        }
        return YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
    }

    /** @param values pairs of placeholder name and value; values are never read as formatting */
    void send(CommandSender to, String key, String... values) {
        TagResolver.Builder tags = TagResolver.builder();
        for (int i = 0; i < values.length; i += 2) {
            tags.resolver(Placeholder.unparsed(values[i], values[i + 1]));
        }
        Component message = MiniMessage.miniMessage().deserialize(texts.getString(key, key), tags.build());
        to.sendMessage(message);
    }
}
