package net.irisshaders.iris.mixin;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = GlStateManager.class, remap = false)
public interface GlStateManagerAccessor {
	@Accessor("blend")
	GlStateManager.BlendState getBLEND();

	@Accessor("blendEnable")
	boolean[] getBLEND_ENABLE();

	@Accessor("COLOR_MASK")
	int[] getCOLOR_MASK();

	@Accessor("depth")
	GlStateManager.DepthState getDEPTH();

	@Accessor("activeTexture")
	int getActiveTexture();

	@Accessor("TEXTURES")
	GlStateManager.TextureState[] getTEXTURES();
}
