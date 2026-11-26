# ARK Performance 0.5.0

For Windows / Steam ARK: Survival Evolved (not Survival Ascended). Target build 21291776; other builds are not verified.

Run Start-ARK-Performance.cmd from this folder. Steam installation auto-detection is attempted, or enter the game root. Close the game before applying. Preview first.

Quality caps shadows, effects, postprocessing and ground clutter at 2; Balanced caps shadows/postprocessing/clutter at 1 and effects at 2; FPS caps all four at 0. Profiles never increase existing integer quality values. All profiles disable existing distance-field AO/shadowing, motion blur and film grain settings; FPS also disables bloom and light shafts if those keys exist. Only existing INI keys are changed. Resolution, scale, texture quality, view distance, VSync and frame limit remain unchanged. No changes to engine binaries, server settings, Windows or anti-cheat.

Original backup and prior versions in ARK-Performance-Backups. Option 8 undoes the last config change (and saves the replaced version). Profiles are cumulative caps; restore/undo before comparing a higher-quality profile. Game may override settings.

For FPS comparison use identical map, position, view, resolution and weather where possible. In-game console: stat fps, stat unit (where available). Record FPS and Game/Draw/GPU milliseconds after warm-up. High Game time suggests game-thread limitation; high Draw suggests render-thread limitation; high GPU suggests GPU limitation. No guaranteed FPS gain.

For Aquatica main-menu freezes use Start-ARK-Diagnostics.cmd separately. It records CPU, memory, I/O, responsiveness and manual F8 markers; it does not directly measure rendered FPS. Baseline first, then change one condition. No verified engine-level fix yet.

References: https://ark.wiki.gg/wiki/Options and https://ark.wiki.gg/wiki/Cheat . Windows execution and performance testing not yet verified.


## Experimental engine patch (0.7.0)
Use Start-ARK-EnginePatch.cmd for quality-preserving streaming experiments instead of graphics profiles. See ENGINE-RESEARCH.md. No verified FPS or startup improvement yet.
