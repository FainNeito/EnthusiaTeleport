## Goal and evidence
Keep cold bed and teleport destinations from blocking ticks on chunk reads. Spark 1xcqZ3sFdQ showed roughly 320 ms waiting on the bed path across six slow ticks.

## Approach and review
Request destination, safety radius and bed chunks asynchronously. Recheck the live target, combat, loaded state and bed identity before moving on the main thread. Poll only while the same request is active, for at most 200 ticks after warmup. Radius above 32 fails closed. Keep the existing movement, success callback and cooldown path. Missing beds are checked after loading.

## Verification
Base 151366f. Before the fix a cold destination moved before its chunk was ready. Afterward Java 25 offline Maven clean package passed 125 tests including negative borders, cancellation, exceptional loads and single completion. Verify a cold /bed, movement cancellation and combat during warmup on SMP after rollout. No live performance claim.
