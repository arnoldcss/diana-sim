package dev.dianasim;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * The Minotaur's thrown axe. It hurts players only, with bleed and without knockback [wiki]. "Slow-moving" [wiki]:
 * it flies straight and slow, so that stepping aside dodges it, but it hits whoever it passes close to.
 */
final class MobAxe extends Snowball {
    /** Blocks a tick: RitualPractice's is 0.55, a little faster here since it is aimed ahead of you [guess]. */
    static final float SPEED = 0.8f;
    /** How close it passes to count, past the player's box: a spinning axe is wider than a snowball. */
    private static final double WIDTH = 0.4;
    private static final int LIFE_TICKS = 60;

    private final SimMob thrower;
    private boolean landed;

    MobAxe(SimMob thrower, LivingEntity body) {
        super(body.level(), body, new ItemStack(Items.IRON_AXE));
        this.thrower = thrower;
        setNoGravity(true);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide() || isRemoved()) return;
        if (tickCount > LIFE_TICKS) {
            discard();
            return;
        }
        for (ServerPlayer player : level().getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(WIDTH), p -> !p.isSpectator())) {
            hit(player);
            return;
        }
    }

    private void hit(ServerPlayer player) {
        if (landed) return;
        landed = true;
        thrower.axeHit(player);
        discard();
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (hit.getEntity() instanceof ServerPlayer player) hit(player);
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!level().isClientSide()) discard();
    }
}
