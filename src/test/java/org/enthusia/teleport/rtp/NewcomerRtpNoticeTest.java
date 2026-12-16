package org.enthusia.teleport.rtp;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.event.player.PlayerQuitEvent;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.enthusia.teleport.config.PluginConfig;
import org.enthusia.teleport.config.PluginConfigManager;
import org.enthusia.teleport.util.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

final class NewcomerRtpNoticeTest {
    private static final String RTP_PERMISSION = "enthusia.teleport.rtp";
    @TempDir Path directory;
    private NewcomerRtpNotice notice;
    private PluginConfig.RtpSettings settings;
    private Player player;
    private RtpManager rtp;
    private Messages messages;

    @BeforeEach
    void setUp() {
        var plugin = mock(EnthusiaTeleportPlugin.class);
        var manager = mock(PluginConfigManager.class);
        var config = mock(PluginConfig.class);
        settings = mock(PluginConfig.RtpSettings.class);
        player = mock(Player.class);
        when(plugin.getDataFolder()).thenReturn(directory.toFile());
        rtp = spy(new RtpManager(plugin));
        messages = mock(Messages.class);
        when(plugin.getPluginConfigManager()).thenReturn(manager);
        when(plugin.getRtpManager()).thenReturn(rtp);
        when(plugin.getMessages()).thenReturn(messages);
        when(messages.rawOr(anyString(), anyString())).thenAnswer(i -> i.getArgument(1));
        when(manager.current()).thenReturn(config);
        when(config.rtp()).thenReturn(settings);
        when(settings.enabled()).thenReturn(true);
        when(settings.newcomer()).thenReturn(new PluginConfig.NewcomerRtpSettings(true, 3, 86400));
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(settings.maxUsesDefault()).thenReturn(1);
        when(settings.rankLimits()).thenReturn(Map.of());
        when(player.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        when(player.getStatistic(Statistic.PLAY_ONE_MINUTE)).thenReturn(0);
        when(player.isOnline()).thenReturn(true);
        when(player.hasPermission(RTP_PERMISSION)).thenReturn(true);
        when(rtp.getUses(player.getUniqueId())).thenReturn(1);
        notice = new NewcomerRtpNotice(plugin);
    }

    @Test
    void firstJoinAndUnsuccessfulSearchesRemainQuietUntilAUseIsRecorded() {
        when(rtp.getUses(player.getUniqueId())).thenReturn(0);
        notice.refresh(player);
        notice.refresh(player);
        verify(player, never()).showBossBar(any());
        when(rtp.getUses(player.getUniqueId())).thenReturn(1);
        notice.refresh(player);
        verify(player).showBossBar(any());
        when(rtp.getUses(player.getUniqueId())).thenReturn(0);
        notice.refresh(player);
        verify(player).hideBossBar(any());
    }

    @Test
    void stockTitleKeepsItsWordsAndColorsImportantValues() {
        notice.refresh(player);
        var capture = ArgumentCaptor.forClass(BossBar.class);
        verify(player).showBossBar(capture.capture());
        var bar = capture.getValue();
        assertEquals(BossBar.Color.RED, bar.color());
        assertEquals(LegacyComponentSerializer.legacyAmpersand().deserialize(
            "&#FFCF1FWilderness RTPs: &#FFF6E02 left &#AD914B| &#FFCF1F/rtp &#AD914B| &#FFF6E0Newcomer playtime left: &#F2D88724h 0m"),
            bar.name());
    }

    @Test
    void customAndBlankBarTemplatesKeepPriorColorsAndSuppression() {
        when(messages.rawOr(eq("rtp.newcomer-boss-bar"), anyString()))
                .thenReturn("&dCustom {remaining} &9[ {time} ]");
        notice.refresh(player);
        var capture = ArgumentCaptor.forClass(BossBar.class);
        verify(player).showBossBar(capture.capture());
        var bar = capture.getValue();
        assertEquals(BossBar.Color.GREEN, bar.color());
        assertEquals(LegacyComponentSerializer.legacyAmpersand().deserialize("&dCustom 2 left &9[ 24h 0m ]"), bar.name());
        when(messages.rawOr(eq("rtp.newcomer-boss-bar"), anyString())).thenReturn("");
        notice.refresh(player);
        verify(player).hideBossBar(bar);
    }

    @Test
    void remainingUsesUpdateInSameBarAndExhaustionRemovesIt() {
        notice.refresh(player);
        var capture = ArgumentCaptor.forClass(BossBar.class);
        verify(player).showBossBar(capture.capture());
        BossBar bar = capture.getValue();
        assertTrue(text(bar).contains("2 left"));
        assertTrue(text(bar).contains("/rtp"));
        assertTrue(text(bar).contains("24h 0m"));
        when(rtp.getUses(player.getUniqueId())).thenReturn(2);
        notice.refresh(player);
        assertTrue(text(bar).contains("1 left"));
        verify(player, times(1)).showBossBar(any());
        when(rtp.getUses(player.getUniqueId())).thenReturn(3);
        notice.refresh(player);
        verify(player).hideBossBar(bar);
    }

    @Test
    void actualHigherAndUnlimitedLimitsAreNotAdvertisedAsThree() {
        when(settings.maxUsesDefault()).thenReturn(10);
        when(rtp.getUses(player.getUniqueId())).thenReturn(2);
        notice.refresh(player);
        var capture = ArgumentCaptor.forClass(BossBar.class);
        verify(player).showBossBar(capture.capture());
        assertTrue(text(capture.getValue()).contains("8 left"));
        when(settings.maxUsesDefault()).thenReturn(-1);
        notice.refresh(player);
        assertTrue(text(capture.getValue()).contains("unlimited"));
    }

    @Test
    void permissionLossAndExactExpiryRemoveBar() {
        notice.refresh(player);
        when(player.hasPermission(RTP_PERMISSION)).thenReturn(false);
        notice.refresh(player);
        verify(player).hideBossBar(any());
        when(player.hasPermission(RTP_PERMISSION)).thenReturn(true);
        when(player.getStatistic(Statistic.PLAY_ONE_MINUTE)).thenReturn(1_727_999);
        notice.refresh(player);
        var capture = ArgumentCaptor.forClass(BossBar.class);
        verify(player, times(2)).showBossBar(capture.capture());
        assertTrue(text(capture.getValue()).contains("1s"));
        when(player.getStatistic(Statistic.PLAY_ONE_MINUTE)).thenReturn(1_728_000);
        notice.refresh(player);
        verify(player, times(2)).hideBossBar(any());
    }

    @Test
    void disabledNoticeRtpPilotAndUnknownPlaytimeNeverShowBar() {
        when(settings.newcomer()).thenReturn(new PluginConfig.NewcomerRtpSettings(true, 3, 86400, false));
        notice.refresh(player);
        when(settings.newcomer()).thenReturn(new PluginConfig.NewcomerRtpSettings(false, 3, 86400));
        notice.refresh(player);
        when(settings.newcomer()).thenReturn(new PluginConfig.NewcomerRtpSettings(true, 3, 86400));
        when(settings.enabled()).thenReturn(false);
        notice.refresh(player);
        when(settings.enabled()).thenReturn(true);
        when(player.getStatistic(Statistic.PLAY_ONE_MINUTE)).thenReturn(-1);
        notice.refresh(player);
        when(player.getStatistic(Statistic.PLAY_ONE_MINUTE)).thenThrow(new IllegalStateException());
        notice.refresh(player);
        verify(player, never()).showBossBar(any());
    }

    @Test
    void quitAndClearHideOnlyOwnedBarsAndReleaseDisplay() {
        notice.refresh(player);
        var quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(player);
        notice.onQuit(quit);
        verify(player).hideBossBar(any());
        notice.refresh(player);
        notice.clear();
        notice.clear();
        verify(player, times(2)).hideBossBar(any());
    }

    private String text(BossBar bar) {
        return ChatColor.stripColor(LegacyComponentSerializer.legacySection().serialize(bar.name()));
    }

    @Test
    void reconnectWithSameUuidReplacesOldPlayerDisplayAndClearsNewOne() {
        notice.refresh(player);
        var oldBar = ArgumentCaptor.forClass(BossBar.class);
        verify(player).showBossBar(oldBar.capture());
        var rejoined = mock(Player.class);
        UUID id = player.getUniqueId();
        when(rejoined.getUniqueId()).thenReturn(id);
        when(rejoined.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        when(rejoined.hasPlayedBefore()).thenReturn(true);
        when(rejoined.getStatistic(Statistic.PLAY_ONE_MINUTE)).thenReturn(250);
        when(rejoined.isOnline()).thenReturn(true);
        when(rejoined.hasPermission(RTP_PERMISSION)).thenReturn(true);
        notice.refresh(rejoined);
        verify(player).hideBossBar(oldBar.getValue());
        verify(rejoined).showBossBar(any());
        notice.clear();
        verify(rejoined).hideBossBar(any());
        verify(player, times(1)).hideBossBar(any());
    }

    @Test
    void returningPlayersSeePlaytimeRemainingInsteadOfAnElapsedDeadline() {
        when(player.getStatistic(Statistic.PLAY_ONE_MINUTE)).thenReturn(1_690_800); // 31 minutes left
        when(player.hasPlayedBefore()).thenReturn(true);
        notice.refresh(player);
        var capture = ArgumentCaptor.forClass(BossBar.class);
        verify(player).showBossBar(capture.capture());
        assertTrue(text(capture.getValue()).contains("31m 0s"));
        assertTrue(text(capture.getValue()).contains("playtime left"));
    }

    @Test
    void exactLegacyLabelBecomesPlaytimeWithoutOverwritingCustomOrBlankTemplates() {
        String key = "rtp.newcomer-boss-bar";
        when(messages.rawOr(eq(key), anyString())).thenReturn(
                "&aWilderness RTPs: &f{remaining} &7| &e/rtp &7| &fNewcomer window: {time}",
                "Custom {time} / {remaining}", "");
        notice.refresh(player);
        var capture = ArgumentCaptor.forClass(BossBar.class);
        verify(player).showBossBar(capture.capture());
        assertTrue(text(capture.getValue()).contains("playtime left"));
        assertEquals(BossBar.Color.RED, capture.getValue().color());
        notice.refresh(player);
        assertEquals(BossBar.Color.GREEN, capture.getValue().color());
        assertEquals("Custom 24h 0m / 2 left", text(capture.getValue()));
        notice.refresh(player);
        verify(player).hideBossBar(capture.getValue());
    }
}
