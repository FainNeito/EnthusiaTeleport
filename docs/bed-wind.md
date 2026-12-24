# Bed explosion handling

Base 22e6a96. Preserve bed records and suppress false notifications for wind
triggers and KEEP. Exercise both event handlers before changing them. Preserve
destructive explosion handling, cancellation rules and deduplication.

## Evidence and review

On 22e6a96, Java 25 was incompatible with the test mocking dependency. Java 21
reproduced two assertion failures before the fix (KEEP and TRIGGER_BLOCK).
After the guard, clean verify passed 67 tests. Rebased on FainNeito's bdd98c6
to preserve 1.2.18 behavior and theming. Maven 3.9.11 clean verify passed 153
tests with no failures or skips there. See bed21red.log, bedgreen.log and
forkgreen.log in Tests job 20261224-060556-VaultWind-84f8c080.

Both monitor handlers keep ignoreCancelled and inspect block lists only for
DESTROY and DESTROY_WITH_DECAY. No storage migration. Existing deleted home
records are not restored. Verify player and breeze charges against both bed
halves, then a genuine break on an isolated server. Local build only, same
version as SMP. Require a versioned release before staging.
