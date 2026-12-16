package dev.mapdl;

import com.mojang.authlib.GameProfile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.storage.TagValueOutput;

/** Turns a client-side entity into the NBT a saved world holds, frozen where it stands. */
final class EntitySnapshot {
    private EntitySnapshot() {}

    /** Null for what doesn't belong to the map: real players, drops, projectiles. */
    static CompoundTag take(Entity entity) {
        if (entity instanceof Player player) return isNpc(player) ? npc(player) : null;
        if (entity instanceof ItemEntity || entity instanceof ExperienceOrb || entity instanceof Projectile) return null;
        // Saved inside its vehicle, except that an NPC is replaced and can't carry it.
        if (entity.isPassenger() && !(entity.getVehicle() instanceof Player vehicle && isNpc(vehicle))) return null;

        CompoundTag tag = save(entity);
        if (tag == null) return null;
        freeze(tag);
        if (entity instanceof Mob) {
            tag.putBoolean("NoAI", true);
            tag.putBoolean("PersistenceRequired", true);
        }
        return tag;
    }

    /** Hypixel gives its NPCs version 2 UUIDs; accounts have version 4. */
    private static boolean isNpc(Player player) {
        return player.getUUID().version() == 2;
    }

    /** Players can't be stored in a world, so an NPC becomes a mannequin with the same skin. */
    private static CompoundTag npc(Player player) {
        Mannequin mannequin = Mannequin.create(EntityTypes.MANNEQUIN, player.level());
        if (mannequin == null) return null;
        mannequin.setUUID(player.getUUID());
        mannequin.snapTo(player.getX(), player.getY(), player.getZ(), player.getYHeadRot(), player.getXRot());
        mannequin.setPose(player.getPose());
        mannequin.setInvisible(player.isInvisible());
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (mannequin.canUseSlot(slot)) mannequin.setItemSlot(slot, player.getItemBySlot(slot).copy());
        }
        CompoundTag tag = save(mannequin);
        if (tag == null) return null;
        // The NPC's own profile name is filler that may not be a legal name, so only the skin is kept.
        GameProfile skin = new GameProfile(player.getUUID(), "NPC", player.getGameProfile().properties());
        tag.store("profile", ResolvableProfile.CODEC, ResolvableProfile.createResolved(skin));
        tag.putBoolean("immovable", true);
        tag.putBoolean("hide_description", true);
        freeze(tag);
        return tag;
    }

    private static void freeze(CompoundTag tag) {
        tag.putBoolean("NoGravity", true);
        tag.putBoolean("Invulnerable", true);
    }

    private static CompoundTag save(Entity entity) {
        try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(entity.problemPath(), MapDownloader.LOGGER)) {
            TagValueOutput output = TagValueOutput.createWithContext(problems, entity.registryAccess());
            return entity.saveAsPassenger(output) ? output.buildResult() : null;
        }
    }
}
