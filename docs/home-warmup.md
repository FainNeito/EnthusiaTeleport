# Home teleport investigation

Base 3533924. Both /home and the /homes menu call HomeGuiManager.teleportToHome. SMP overrides teleport.failed with the reported wording. That message alone cannot distinguish a failed future, timeout or Bukkit refusal. The live panel rejected the oversized log and no historical cancellation attribution was available.

## Requirements and implementation
Avoid synchronous reads before loading. Recheck the immutable home identity and location after warmup and before moving, including force. Keep the clickable unsafe-home warning for ordinary requests. Allow one fresh destination check after speculative load failure, respecting the existing time bound. Do not retry a refused move. Observe the synchronous plugin teleport event at MONITOR without changing it. Report loading, denied and other failed moves separately. Log player and state without coordinates. Event observations cannot name a cancelling plugin.

## Verification
Java 25 Maven clean package on the isolated D drive copy. homered.log caught premature block access and incorrect failure feedback. homered2.log reproduced stale prefetch failure with an available chunk. homegreen3.log passed all 129 tests including cancellation, deletion during force, safety confirmation and successful completion. Theme inventory adjusted for three new keys. No production changes or live reproduction. Before rollout test a cold home, a home made unsafe during warmup and a protected destination on an isolated Leaf server.

## 1.2.16 home chunk timeout follow-up

SMP 1.2.15 reported two preparation timeouts. The logs did not identify the state of the Paper requests. From fork/main 0e9135f, reproduce stalled and completed-but-unloaded home requests, bound retries, then check cancellation and the existing safety gates.

Both new tests failed on the base. The stalled request never escalated and the completed-but-unloaded fixture issued 201 requests. Keep the normal warmup request and allow one urgent asynchronous request after 20 waiting ticks or immediately on completion if still cold. Require live readiness. Preserve the 200-poll deadline, combat cancellation, home revalidation and one move attempt. Failure diagnostics include request states and elapsed tick budget without coordinates.

Reviewed both home entry points and the shared scheduler. Non-home loads retain their prior path. Java 25 with Byte Buddy experimental mode, offline Maven clean verify, 134 passed including cancellation during escalation and dual failure. Mocked Paper tests cannot prove live queue behavior. Local build only. Verify cold same-world and cross-world homes and cancellation on Leaf before rollout.

## Bed and anchor follow-up

Extend the same bounded loading policy to the bed block plus safe search area and the anchor plus adjacent landings. Route new shortcuts through existing ownership and permission checks. Keep /sethome as the creation command. Regular homes sharing selector names remain reachable via /home sethome <name>.

Base 4be08ec failed the new bed retry and command routing tests and attempted a block read on cold anchor lookup (bed-red.log). Review caught a missing home permission in the draft descriptor. Added explicit checks for both home and anchor. Final offline Maven clean verify passed 141 tests (bed-final.log), including renamed and missing/blocked destination behavior, cold bed validation and adjacent anchor landing. These tests mock Paper. No evidence establishes whether the reported player still has a saved bed. No production changes. Test a renamed bed and a depleted anchor after warmup on a server before deployment.
