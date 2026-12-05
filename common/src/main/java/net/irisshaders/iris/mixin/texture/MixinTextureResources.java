package net.irisshaders.iris.mixin.texture;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Transparency;
import com.mojang.renderpearl.api.textures.GpuSampler;
import net.irisshaders.iris.mixinterface.AbstractTextureExtended;
import net.minecraft.client.renderer.texture.TextureResources;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Supplier;

@Mixin(TextureResources.class)
public abstract class MixinTextureResources implements AbstractTextureExtended {
	@Unique
	private @Nullable Transparency iris$transparency;

	@Override
	public @Nullable Transparency iris$getTransparency() {
		return this.iris$transparency;
	}

	@Override
	public void iris$setTransparency(@Nullable Transparency transparency) {
		this.iris$transparency = transparency;
	}

	@Inject(method = "from2dImage(Ljava/util/function/Supplier;Lcom/mojang/blaze3d/platform/NativeImage;Lcom/mojang/renderpearl/api/textures/GpuSampler;)Lnet/minecraft/client/renderer/texture/TextureResources;", at = @At("RETURN"))
	private static void iris$recordTransparency(Supplier<String> label, NativeImage image, GpuSampler sampler,
		CallbackInfoReturnable<TextureResources> cir) {
		((AbstractTextureExtended) (Object) cir.getReturnValue()).iris$setTransparency(image.computeTransparency());
	}
}
