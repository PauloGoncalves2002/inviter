# Inviter

A small Paper plugin that lets players invite others to a whitelisted Minecraft server, and records who invited whom and when.

## Install

1. Download the `.jar` from [Releases](../../releases/latest) into the server's `plugins` folder.
2. Restart the server.
3. Make sure that the whitelist is on: `/whitelist on`.

Needs Paper 1.21 or newer and Java 21 or newer. Every build is tested on real Paper 1.21.4 and 26.3 servers.

## Commands

| Command | What it does | Permission | Default |
| --- | --- | --- | --- |
| `/invite <player>` | Adds the player to the whitelist and records the invite | `inviter.invite` | operators |
| `/invitecheck <player>` or `/invite check <player>` | Shows who invited a player, and when | `inviter.check` | everyone |
| `/invite tree [player]` | Shows all invites as a tree, or only those below one player | `inviter.tree` | everyone |
| `/invite reload` | Reloads the configuration and the messages | `inviter.reload` | operators |

Permissions work with any permission plugin. With LuckPerms, to let everyone invite:

```
/lp group default permission set inviter.invite true
```

## Configuration

`plugins/Inviter/config.yml` sets the language (`en` or `pt`), the allowed names and the date format. The messages are in `plugins/Inviter/lang/`, where you can edit them or add another language.

Invites are kept in `plugins/Inviter/invites.json`.

**Offline-mode servers:** Minecraft treats `Steve` and `steve` as different players there, so invite people with exactly the name they join with.

**Coming from InvitePlugin:** remove the old `.jar` and copy its `invite-log.json` to `plugins/Inviter/` before the first start. The old invites are imported, and the `inviteplugin.invite` permission keeps working.

## Build

```
mvn package
```

The `.jar` is created in `target/`.

## License

[MIT](LICENSE)
