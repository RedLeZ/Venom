package me.redlez.venomlan.mixin;

import com.mojang.authlib.GameProfile;
import me.redlez.venomlan.SkinStore;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Swaps in the skin a Venom friend chose. */
@Mixin(PlayerInfo.class)
public abstract class PlayerInfoMixin {
 @Shadow public abstract GameProfile getProfile();

 @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
 private void venomSkin(CallbackInfoReturnable<PlayerSkin> result) {
  var skin = SkinStore.find(getProfile().getName());
  if (skin != null) result.setReturnValue(skin);
 }
}
