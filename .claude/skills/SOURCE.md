# Agent skills (vendored)

Claude Code loads the skills and agents in `.claude/` automatically, so every session on this repository can use them.
Where a skill differs from the project rules in `CLAUDE.md`, the project rules win.

| Files | Source | Version | License |
|---|---|---|---|
| All skills except the two below, `.claude/references/`, `.claude/agents/` | [addyosmani/agent-skills](https://github.com/addyosmani/agent-skills) | 0.6.22, commit abeb209c43eb9fff62ab078d48c16d8d11d6257c | MIT, `LICENSE-agent-skills` |
| `testing-setup`, `android-permissions-security` | [android/skills](https://github.com/android/skills) | commit c3391a1fd07434c7d4e4b34838cbca26e5f569d0 | Apache-2.0, `LICENSE-android-skills` |

All files are unchanged copies.

- Not taken over from agent-skills: the plugin's hooks and slash commands. `Invoke via` lines that name such commands
  do not apply here.
- `testing-setup` suggests installing test libraries. New packages need Benji's approval first.

To update: read the changes first, then copy the folders from a newer release over these and change this table.
