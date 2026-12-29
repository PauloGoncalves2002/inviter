package io.github.paulogoncalves2002.inviter;

/**
 * One invite. The UUIDs and the time can be null in records imported from the old log.
 *
 * @param time ISO-8601 instant
 */
public record Invite(String player, String playerId, String inviter, String inviterId, String time) {
}
