package dev.dianasim;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Hits between players of the ritual and mythological mobs, in SkyBlock numbers. Both sides keep their own SkyBlock
 * health; the vanilla health is only a bar that follows it. The game's own damage amount is turned into what moves
 * that bar to the right place, and the hit is booked once the game let it land.
 */
public final class Combat {
    private Combat() {}

    /** The next hit, decided by whoever hits; null to work it out from the hitter's stats. */
    private static Hit forced;
    /** What the arrows mobs shoot do, in SkyBlock numbers. */
    private static final Map<Entity, Double> MOB_SHOTS = new WeakHashMap<>();

    /**
     * Hurts through the game, so that every rule about who can be hurt when still holds, with this hit. On a mob it is
     * the hit; on a player, a mob's damage before Defense.
     */
    public static boolean hurt(LivingEntity target, DamageSource source, Hit hit) {
        if (hit.kind() == Hit.Kind.MELEE && target instanceof ServerPlayer player && SimPlayer.of(player) != null
            && SimPlayer.of(player).dodges()) return false;
        forced = hit;
        try {
            return target.hurtServer((ServerLevel) target.level(), source, 1);
        } finally {
            forced = null;
        }
    }

    static void shot(Entity arrow, double damage) {
        MOB_SHOTS.put(arrow, damage);
    }

    public static float scale(LivingEntity target, DamageSource source, float amount) {
        Hit hit = forced;
        forced = null;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
        SimMob mob = SimMob.of(target);
        if (mob != null) {
            if (!(source.getEntity() instanceof ServerPlayer player) || SimPlayer.of(player) == null) return amount;
            if (hit == null) hit = SimPlayer.of(player).hitOn(mob, source);
            // The cooldown is the sim's, by Attack Speed, not the game's half second.
            target.invulnerableTime = 0;
            return mob.prepare(player, hit);
        }
        if (target instanceof ServerPlayer player && SimPlayer.of(player) != null) {
            SimPlayer sim = SimPlayer.of(player);
            SimMob from = SimMob.of(source.getEntity());
            if (from == null) return sim.prepare(sim.fromVanilla(amount));
            double damage = hit != null ? hit.amount() : MOB_SHOTS.getOrDefault(source.getDirectEntity(), (double) amount);
            player.invulnerableTime = 0;
            return sim.prepare(sim.afterDefense(damage, from));
        }
        return amount;
    }

    /** Mythological mobs push no player [wiki]; the throws they do on purpose set the motion themselves. */
    public static boolean noKnockback(LivingEntity target, DamageSource source) {
        return target instanceof ServerPlayer && source != null && SimMob.of(source.getEntity()) != null;
    }
}
