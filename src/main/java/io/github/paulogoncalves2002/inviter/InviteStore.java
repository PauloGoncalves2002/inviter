package io.github.paulogoncalves2002.inviter;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Keeps the invites in invites.json. Used from the main thread only. */
public final class InviteStore {

    private static final DateTimeFormatter OLD_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String OLD_SEPARATOR = " on ";

    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private final Path file;
    private final Path oldFile;
    private final Logger logger;
    private final List<Invite> invites = new ArrayList<>();

    public InviteStore(Path folder, Logger logger) {
        this.file = folder.resolve("invites.json");
        this.oldFile = folder.resolve("invite-log.json");
        this.logger = logger;
    }

    public void load() throws IOException {
        invites.clear();
        if (Files.exists(file)) {
            try {
                Invite[] loaded = gson.fromJson(Files.readString(file), Invite[].class);
                if (loaded != null) {
                    for (Invite invite : loaded) {
                        if (invite != null && invite.player() != null && invite.inviter() != null) {
                            invites.add(invite);
                        }
                    }
                }
            } catch (JsonParseException e) {
                invites.clear();
                setAside(file, e);
            }
        } else if (Files.exists(oldFile)) {
            importOld();
        }
    }

    /** Reads the old format: {"player": "inviter on 2025-01-03 18:52:00"}. */
    private void importOld() throws IOException {
        try {
            JsonElement root = JsonParser.parseString(Files.readString(oldFile));
            if (!root.isJsonObject()) {
                return;
            }
            JsonObject entries = root.getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : entries.entrySet()) {
                if (entry.getValue().isJsonPrimitive()) {
                    invites.add(parseOld(entry.getKey(), entry.getValue().getAsString()));
                }
            }
        } catch (JsonParseException e) {
            invites.clear();
            setAside(oldFile, e);
            return;
        }
        save();
        logger.info("Imported " + invites.size() + " invite(s) from " + oldFile.getFileName());
    }

    private static Invite parseOld(String player, String details) {
        int split = details.lastIndexOf(OLD_SEPARATOR);
        if (split > 0) {
            try {
                String time = LocalDateTime.parse(details.substring(split + OLD_SEPARATOR.length()), OLD_DATE)
                        .atZone(ZoneId.systemDefault()).toInstant().toString();
                return new Invite(player, null, details.substring(0, split), null, time);
            } catch (DateTimeParseException ignored) {
                // Not the expected text: keep all of it as the inviter.
            }
        }
        return new Invite(player, null, details, null, null);
    }

    /** Never overwrite a log that cannot be read: keep it under another name. */
    private void setAside(Path broken, JsonParseException cause) throws IOException {
        Path target = broken.resolveSibling(broken.getFileName() + ".broken-" + System.currentTimeMillis());
        Files.move(broken, target);
        logger.log(Level.SEVERE, broken.getFileName() + " is damaged. It was kept as " + target.getFileName()
                + " and a new log was started.", cause);
    }

    /** Adds an invite, replacing an earlier one for the same player. */
    public void add(Invite invite) throws IOException {
        invites.removeIf(old -> old.player().equals(invite.player())
                || (old.playerId() != null && old.playerId().equals(invite.playerId())));
        invites.add(invite);
        save();
    }

    private void save() throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, gson.toJson(invites), StandardCharsets.UTF_8);
        try {
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Invites for a name, ignoring case. Offline-mode servers can have more than one. */
    public List<Invite> find(String player) {
        return invites.stream().filter(invite -> invite.player().equalsIgnoreCase(player)).toList();
    }

    public List<Invite> all() {
        return List.copyOf(invites);
    }
}
