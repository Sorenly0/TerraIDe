# Engine optimization research (0.7.0)

Goal: improve frame pacing / startup without changing resolution, textures, shadows, LOD, effects, gameplay or anti-cheat. This is an experimental configuration patch, not a binary engine fix.

## Evidence
- ARK official July 2025 posts: shader issues, level streaming work, low FPS; July 28 report: slow PrimalGameData load after July 25 update; Sept 18 workaround: wait in menu. https://steamcommunity.com/app/346110/allnews/?l=english
- UE4 streaming discussion by Epic explains disk reads vs object creation/registration on game thread, time budget in ms, and tradeoff with loading duration: https://forums.unrealengine.com/t/sub-level-streaming-fps-drops/433646
- Older ARK community server API headers expose UEngine AsyncLoadingTimeLimit, PriorityAsyncLoadingExtraTime, LevelStreamingActorsUpdateTimeLimit. This corroborates field names in an older branch, not support in the current Windows client: https://github.com/Michidu/ARK-Server-API/blob/master/version/Core/Public/API/ARK/GameMode.h

## Experiments
Streaming: cap existing positive normal async load and actor registration budgets at 3 ms. Priority: separately cap existing priority extra budget at 10 ms. These caps are trial values, not ARK defaults or proven optima. Slower completion or delayed objects can occur. Missing or ambiguous keys are skipped; inherited declarations are overridden in the user's Engine.ini. The installed INI evidence is not proof the running executable uses a setting; validate with measurements. No forcing async thread, new renderer, GC, memory pool, shader cache, binary hooks or asset deletion.

Run Start-ARK-EnginePatch.cmd. Preview option 1, apply option 2. Restore option 5 before trying the independent priority experiment (3/4). Status option 6. Keep original config and test same conditions. No settings in GameUserSettings.ini are changed; previous graphics profile changes must be restored separately if applied earlier. Engine.ini is backed up byte-for-byte; if it changes afterward, automatic restore refuses rather than clobber later edits; original backup path appears in the log. No access to installed game or Windows runtime from this development environment.

Measure baseline first, then patched: same map/position and settings, repeat at least three starts (cold and warm separately); observe menu freeze markers using Start-ARK-Diagnostics.cmd -Seconds 720; in-game use available stat commands or external frame capture (e.g. PresentMon) for median FPS, 1% low and frame-time spikes. Keep only if repeatable improvement and no visual degradation/streaming or multiplayer regressions. Verify changes against build; Steam updates may alter behavior. For true binary/asset fixes, need installed-file audit and traces; source code for ARK fork unavailable.
