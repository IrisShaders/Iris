package net.irisshaders.iris.pbr.texture;

import net.minecraft.client.renderer.texture.TextureHandle;
import org.jetbrains.annotations.NotNull;

public interface PBRTextureHolder {
	@NotNull TextureHandle normalTexture();

	@NotNull TextureHandle specularTexture();
}
