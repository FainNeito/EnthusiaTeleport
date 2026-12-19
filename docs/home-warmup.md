# Home teleport investigation

Base 3533924. Both /home and the /homes menu call HomeGuiManager.teleportToHome. SMP overrides teleport.failed with the reported wording. That message alone cannot distinguish a failed future, timeout or Bukkit refusal. The live panel rejected the oversized log and no historical cancellation attribution was available.

## Requirements and implementation
Avoid synchronous reads before loading. Recheck the immutable home identity and location after warmup and before moving, including force. Keep the clickable unsafe-home warning for ordinary requests. Allow one fresh destination check after speculative load failure, respecting the existing time bound. Do not retry a refused move. Observe the synchronous plugin teleport event at MONITOR without changing it. Report loading, denied and other failed moves separately. Log player and state without coordinates. Event observations cannot name a cancelling plugin.

## Verification
Java 25 Maven clean package on the isolated D drive copy. homered.log caught premature block access and incorrect failure feedback. homered2.log reproduced stale prefetch failure with an available chunk. homegreen3.log passed all 129 tests including cancellation, deletion during force, safety confirmation and successful completion. Theme inventory adjusted for three new keys. No production changes or live reproduction. Before rollout test a cold home, a home made unsafe during warmup and a protected destination on an isolated Leaf server.
