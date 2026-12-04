package net.irisshaders.iris.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.backend.opengl.GlDevice;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import net.irisshaders.iris.pbr.TextureInfoCache;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.ByteBuffer;

@Mixin(GlDevice.class)
public abstract class MixinGlTextureAllocation {
	@Shadow
	public abstract GlStateManager stateManager();

	@WrapOperation(method = "createTexture", at = @At(value = "INVOKE",
		target = "Lorg/lwjgl/opengl/GL33C;glTexImage2D(IIIIIIIILjava/nio/ByteBuffer;)V"))
	private void iris$allocateTextureMip(int target, int level, int internalFormat, int width, int height, int border, int format,
		int type, @Nullable ByteBuffer pixels, Operation<Void> original) {
		width = Math.max(1, width);
		height = Math.max(1, height);
		original.call(target, level, internalFormat, width, height, border, format, type, pixels);
		if (level == 0) {
			TextureInfoCache.INSTANCE.onTextureAllocated(this.stateManager(), internalFormat, width, height);
		}
	}
}
