package dev.dianasim;

import io.netty.buffer.Unpooled;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/**
 * The sidebar and the tab list line that make the client think it is in the Hub. Sent straight to
 * each player rather than through the server's scoreboard, since everyone has their own purse.
 */
final class HubLook {
    /** SBO only counts as on SkyBlock, and only times the spade, with SKYBLOCK in the title. */
    private static final Objective SIDEBAR = new Objective(new Scoreboard(), "SBScoreboard", ObjectiveCriteria.DUMMY,
        Component.literal("§e§lSKYBLOCK SIM"), ObjectiveCriteria.RenderType.INTEGER, false, BlankFormat.INSTANCE);
    /** Coloured by style: SBO wants the bare text to start with "Area: ". */
    private static final Component AREA = Component.literal("Area: ").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
        .append(Component.literal("Hub").withStyle(style -> style.withColor(ChatFormatting.GRAY).withBold(false)));
    private static final UUID AREA_ID = UUID.nameUUIDFromBytes("dianasim:area".getBytes());
    /**
     * SBO reads the pet from the line after "Pet:" in the order the client keeps tab entries: a hash map by UUID.
     * These two have the same hash, so they share a bucket in the order they were added, header first.
     */
    private static final UUID PET_HEADER_ID = new UUID(0x5065_7448_6561_6465L, 0);
    private static final UUID PET_ID = new UUID(0, 0x5065_7448_6561_6465L);
    private static final Component PET_HEADER = Component.literal("Pet:").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);

    private HubLook() {}

    static void show(ServerPlayer player, long purse, Pet pet) {
        player.connection.send(new ClientboundSetObjectivePacket(SIDEBAR, ClientboundSetObjectivePacket.METHOD_ADD));
        player.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, SIDEBAR));
        refresh(player, purse, pet);
    }

    /** Also repeats what hasn't changed: the client forgets the area on a lobby swap. */
    static void refresh(ServerPlayer player, long purse, Pet pet) {
        player.connection.send(new ClientboundSetObjectivePacket(SIDEBAR, ClientboundSetObjectivePacket.METHOD_CHANGE));
        List<String> lines = List.of("", " §7⏣ §bHub", " ", "§fPurse: §6" + String.format(Locale.US, "%,d", purse), "  ", "§ediana-sim");
        for (int i = 0; i < lines.size(); i++) {
            player.connection.send(new ClientboundSetScorePacket("line" + i, SIDEBAR.getName(), lines.size() - i,
                Optional.of(Component.literal(lines.get(i))), Optional.empty()));
        }
        player.connection.send(entry(player, AREA_ID, "!area", AREA));
        player.connection.send(entry(player, PET_HEADER_ID, "!pet", PET_HEADER));
        player.connection.send(entry(player, PET_ID, "!pet2", petLine(pet)));
    }

    /**
     * " [Lvl 100] Griffin" with the summoned pet's name in its rarity colour, as a style: SBO takes the rarity from the
     * first colour after the level.
     */
    static Component petLine(Pet pet) {
        if (pet == null) return Component.literal(" No pet selected").withStyle(ChatFormatting.GRAY);
        ChatFormatting rarity = ChatFormatting.getByCode(pet.rarity().colour.charAt(1));
        return Component.literal(" [Lvl " + pet.level() + "] ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(pet.type().label).withStyle(rarity));
    }

    /** A tab list entry for nobody. The packet can only be made from real players, so this reads one from bytes. */
    private static ClientboundPlayerInfoUpdatePacket entry(ServerPlayer player, UUID id, String name, Component text) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess());
        try {
            buf.writeEnumSet(EnumSet.of(
                ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
                ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED,
                ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME), ClientboundPlayerInfoUpdatePacket.Action.class);
            buf.writeVarInt(1);
            buf.writeUUID(id);
            ByteBufCodecs.PLAYER_NAME.encode(buf, name);
            buf.writeVarInt(0); // no skin
            buf.writeBoolean(true);
            buf.writeBoolean(true);
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, text);
            return ClientboundPlayerInfoUpdatePacket.STREAM_CODEC.decode(buf);
        } finally {
            buf.release();
        }
    }
}
