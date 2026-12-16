package dev.dianasim.mixin;

import dev.dianasim.Combat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hits between players and mythological mobs: attributes, Defense, and no knockback for players. */
@Mixin(LivingEntity.class)
public class CombatMixin {
    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
    private float dianasim$scale(float amount, ServerLevel level, DamageSource source) {
        return Combat.scale((LivingEntity) (Object) this, source, amount);
    }

    @Inject(method = "knockback(DDDLnet/minecraft/world/damagesource/DamageSource;FZ)V", at = @At("HEAD"), cancellable = true)
    private void dianasim$knockback(double strength, double x, double z, DamageSource source, float damage, boolean blocked, CallbackInfo info) {
        if (Combat.noKnockback((LivingEntity) (Object) this, source)) info.cancel();
    }
}
