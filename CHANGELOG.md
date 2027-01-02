# Changelog

## Unreleased

- Shorter player messages, most now fit on one chat line, and shorter share dialog buttons ("Send to ticked", "Send to all here (N)"). Unit tests pass; the live bot suite's expected wording was updated but not run, and nothing was seen in a real game client.
- The coordinates-only line and clock have more room at the top and right (K1032). The default vertical offset is now 4, and the right end sits 197 GUI pixels right of center. New players start there, and `/hud corner right` restores both configured offsets. Saved positions are kept when the server uses the built-in defaults.
