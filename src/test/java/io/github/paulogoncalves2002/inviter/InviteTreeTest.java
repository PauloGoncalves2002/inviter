package io.github.paulogoncalves2002.inviter;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InviteTreeTest {

    private static Invite invite(String player, String inviter) {
        return new Invite(player, null, inviter, null, null);
    }

    private static List<String> text(List<InviteTree.Line> lines) {
        return lines.stream().map(line -> line.branch() + line.player()).toList();
    }

    @Test
    void nestsInvites() {
        List<Invite> invites = List.of(invite("Bob", "Alice"), invite("Carl", "bob"), invite("Dora", "Alice"));
        assertEquals(List.of("Alice", "├ Bob", "│ └ Carl", "└ Dora"), text(InviteTree.all(invites)));
        assertEquals(List.of("Bob", "└ Carl"), text(InviteTree.below(invites, "BOB")));
        assertEquals(List.of(), text(InviteTree.below(invites, "Nobody")));
    }

    @Test
    void showsCirclesOnce() {
        List<Invite> invites = List.of(invite("Bob", "Alice"), invite("Alice", "Bob"), invite("Me", "Me"));
        assertEquals(List.of("Bob", "└ Alice", "Me"), text(InviteTree.all(invites)));
    }

    @Test
    void followsRenamedPlayersById() {
        List<Invite> invites = List.of(new Invite("OldName", "id-1", "Alice", null, null),
                new Invite("Carl", "id-2", "NewName", "id-1", null));
        assertEquals(List.of("Alice", "└ OldName", "   └ Carl"), text(InviteTree.all(invites)));
    }
}
