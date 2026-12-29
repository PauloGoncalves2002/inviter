package io.github.paulogoncalves2002.inviter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Turns the flat list of invites into the lines of a tree. */
public final class InviteTree {

    /** @param invite null for someone at the top who was not invited by anyone on record */
    public record Line(String branch, String player, Invite invite) {
    }

    private final Map<String, List<Invite>> roots = new LinkedHashMap<>();
    private final Map<Invite, List<Invite>> children = new IdentityHashMap<>();
    private final Set<Invite> shown = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Line> lines = new ArrayList<>();
    private final List<Invite> invites;

    private InviteTree(List<Invite> invites) {
        this.invites = invites;
        for (Invite invite : invites) {
            Invite parent = parentOf(invite);
            if (parent == null) {
                roots.computeIfAbsent(invite.inviter(), key -> new ArrayList<>()).add(invite);
            } else {
                children.computeIfAbsent(parent, key -> new ArrayList<>()).add(invite);
            }
        }
    }

    public static List<Line> all(List<Invite> invites) {
        InviteTree tree = new InviteTree(invites);
        tree.roots.forEach((name, invited) -> {
            tree.lines.add(new Line("", name, null));
            tree.append(invited, "");
        });
        // People who invited each other in a circle have no top, so start anywhere.
        for (Invite invite : invites) {
            if (!tree.shown.contains(invite)) {
                tree.start(invite);
            }
        }
        return tree.lines;
    }

    /** Only the part of the tree below one player. */
    public static List<Line> below(List<Invite> invites, String player) {
        InviteTree tree = new InviteTree(invites);
        for (Invite invite : invites) {
            if (invite.player().equalsIgnoreCase(player) && !tree.shown.contains(invite)) {
                tree.start(invite);
            }
        }
        tree.roots.forEach((name, invited) -> {
            if (name.equalsIgnoreCase(player)) {
                tree.lines.add(new Line("", name, null));
                tree.append(invited, "");
            }
        });
        return tree.lines;
    }

    private void start(Invite invite) {
        shown.add(invite);
        lines.add(new Line("", invite.player(), invite));
        append(children.getOrDefault(invite, List.of()), "");
    }

    private void append(List<Invite> invited, String indent) {
        List<Invite> pending = invited.stream().filter(invite -> !shown.contains(invite)).toList();
        for (int i = 0; i < pending.size(); i++) {
            Invite invite = pending.get(i);
            boolean last = i == pending.size() - 1;
            shown.add(invite);
            lines.add(new Line(indent + (last ? "└ " : "├ "), invite.player(), invite));
            append(children.getOrDefault(invite, List.of()), indent + (last ? "   " : "│ "));
        }
    }

    private Invite parentOf(Invite invite) {
        Invite sameName = null;
        Invite similarName = null;
        for (Invite other : invites) {
            if (invite.inviterId() != null && invite.inviterId().equals(other.playerId())) {
                return other;
            }
            // Different known ids are different people, whatever the name says.
            if (invite.inviterId() != null && other.playerId() != null) {
                continue;
            }
            if (invite.inviter().equals(other.player())) {
                sameName = other;
            } else if (invite.inviter().equalsIgnoreCase(other.player())) {
                similarName = other;
            }
        }
        return sameName != null ? sameName : similarName;
    }
}
