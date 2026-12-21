package com.fxk.sync;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.UUID;

/**
 * Appends the FXK logo glyph (custom bitmap font) next to a player's nickname.
 */
public final class BadgeRenderer {
    public static final String GLYPH = "\uE000";
    private static final Identifier BADGE_FONT = Identifier.of("fxksync", "logo");
    private static final Text BADGE = Text.literal(GLYPH).styled(style -> style.withFont(BADGE_FONT));
    private static final Text SPACE = Text.literal(" ");

    private BadgeRenderer() {
    }

    public static Text appendBadge(Text original, String playerName, UUID playerUuid) {
        if (original == null) return null;
        SyncConfig config = SyncConfig.get();
        if (!config.enabled || !config.showBadge) return original;
        if (original.getString().contains(GLYPH)) return original;
        if (!SyncManager.isTracked(playerUuid, playerName)) return original;
        return Text.empty().append(original).append(SPACE).append(BADGE);
    }
}
