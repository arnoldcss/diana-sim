package dev.dianasim;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Mobs the client tests need in an exact place. */
public final class TestMobs {
    private TestMobs() {}

    /** A mob nobody here dug out, standing still. Returns the id of its body. */
    public static int foreign(ServerPlayer player, SimMob.Kind kind, Vec3 at) {
        Vec3 stood = player.position();
        List<SimMob> before = List.copyOf(SimMob.all());
        player.setPos(at);
        SimPlayer.of(player).spawnMob(kind);
        player.setPos(stood);
        SimMob made = SimMob.all().stream().filter(m -> !before.contains(m)).findFirst().orElseThrow();
        made.freeze();
        return made.entity().getId();
    }

    /** A mob whose plate has nothing but the given text. */
    public static int named(ServerPlayer player, String plate, Vec3 at) {
        ServerLevel level = player.level();
        Mob body = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
        var stand = EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
        body.snapTo(at.x, at.y, at.z, 0, 0);
        body.setNoAi(true);
        stand.snapTo(at.x, at.y + 2.2, at.z, 0, 0);
        stand.setInvisible(true);
        stand.setMarker(true);
        stand.setNoGravity(true);
        stand.setCustomName(Component.literal(plate));
        stand.setCustomNameVisible(true);
        level.addFreshEntity(body);
        level.addFreshEntity(stand);
        return body.getId();
    }
}
