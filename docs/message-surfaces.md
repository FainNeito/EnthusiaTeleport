# EnthusiaTeleport player-message surfaces

| Surface | Entry points |
| --- | --- |
| 119 bundled message templates | Player command success, failure and help; home/bed/anchor/spawn/back/RTP; ignore and teleport requests; staff actions and in-game performance responses; inventory swap links and configurable menu titles. |
| Direct command feedback | Bed list, actions and migration help; invalid usage in /sethome, /delhome, /tpa and aliases, /tpignore, /invsee and /endersee; the existing /spawn usage, missing spawn, /eteleport staff help and reload failures. |
| Homes and bed management | Seven titled inventory views covering own/admin/over-limit homes, bed list/confirmation, staff inventory and ender chest. Item names, coordinate/instruction lore, arrows, confirmation and empty space keep their original meanings. |
| Clickable messages | Existing /rtp and /sethome base newcomer actions; home-safe override, offline player spawn fallback, and two staff inventory swap links. Actions and permissions are unchanged. |
| Newcomer counter | Existing #5 red bar and stock gold/cream title. Player eligibility, custom title behavior, remaining uses, and last-use removal are unchanged. |

The palette is applied only to owned player-facing text. Operator templates that differ from the exact bundled values keep their formatting. Blank values are not replaced by themed stock strings. The older Bed fallback deliberately still uses its own fixed copy when the bed message is missing or empty. That is how the existing branch behaves.

Use cream and gold on dark chat or tooltip backgrounds, copper for separators and light coral for warnings. Light inventory panels use related dark crimson, copper and amber foregrounds. Preserve existing formatting weight, glyphs and command spellings. Runtime names, coordinates and lookups are inserted after formatting, as text rather than styles.

Paper's own generic errors and /help rendering, metadata descriptions, console formatting, server logs, permission/command packets and player-owned inventory data are not plugin message templates. The repository contains no proxy chat sender or action-bar/title sender; the newcomer bar is its only boss-bar surface. The unregistered legacy TpCommand and its unavailable keys are not new public commands.

For a new built-in string, use the themed rendering helpers. For saved message overrides, keep the original legacy pipeline. Verify rendered text, inherited colors, actions and menu/permission routing separately.
