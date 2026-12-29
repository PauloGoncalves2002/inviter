package io.github.paulogoncalves2002.inviter;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InviteStoreTest {

    @TempDir
    Path folder;

    private InviteStore open() throws IOException {
        InviteStore store = new InviteStore(folder, Logger.getLogger("test"));
        store.load();
        return store;
    }

    @Test
    void keepsInvitesAfterARestart() throws IOException {
        open().add(new Invite("Bob", "id-b", "Alice", "id-a", "2026-01-01T10:00:00Z"));
        assertEquals("Alice", open().find("bob").getFirst().inviter());
    }

    @Test
    void replacesAnEarlierInviteForTheSamePlayer() throws IOException {
        InviteStore store = open();
        store.add(new Invite("Bob", "id-b", "Alice", null, null));
        store.add(new Invite("Bobby", "id-b", "Carl", null, null));
        assertEquals(List.of("Bobby"), store.all().stream().map(Invite::player).toList());
    }

    @Test
    void importsTheOldLog() throws IOException {
        Files.writeString(folder.resolve("invite-log.json"),
                "{\"Bob\":\"Alice on 2025-01-03 18:52:00\",\"Eve\":\"someone\"}");
        InviteStore store = open();
        assertEquals("Alice", store.find("Bob").getFirst().inviter());
        assertNotNull(store.find("Bob").getFirst().time());
        assertEquals("someone", store.find("Eve").getFirst().inviter());
        assertNull(store.find("Eve").getFirst().time());
        assertTrue(Files.exists(folder.resolve("invites.json")));
    }

    @Test
    void acceptsAnEmptyOldLog() throws IOException {
        Files.writeString(folder.resolve("invite-log.json"), "");
        assertTrue(open().all().isEmpty());
    }

    @Test
    void keepsADamagedLog() throws IOException {
        Files.writeString(folder.resolve("invites.json"), "[{\"player\":");
        assertTrue(open().all().isEmpty());
        try (var files = Files.list(folder)) {
            assertTrue(files.anyMatch(file -> file.getFileName().toString().startsWith("invites.json.broken-")));
        }
    }
}
