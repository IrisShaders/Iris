package net.irisshaders.iris.mixin.texture.pbr;

import net.irisshaders.iris.pbr.TextureTracker;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.renderer.texture.TextureProviderMipped2d;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({TextureProvider2d.class, TextureProviderMipped2d.class})
public class MixinTextureProvider2d {
	@Inject(method = "createTexture(Lnet/minecraft/client/renderer/texture/TextureContents;Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/texture/TextureResources;", at = @At("RETURN"))
	private void iris$trackResourceTexture(TextureContents contents, Identifier identifier, CallbackInfoReturnable<TextureResources> cir) {
		TextureTracker.INSTANCE.trackTexture(cir.getReturnValue().texture(), identifier);
	}
}
