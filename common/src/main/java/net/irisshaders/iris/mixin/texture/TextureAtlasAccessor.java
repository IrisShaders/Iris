package net.irisshaders.iris.mixin.texture;

import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;
import java.util.Map;

@Mixin(TextureAtlas.class)
public interface TextureAtlasAccessor {
	@Accessor("texturesByName")
	Map<Identifier, TextureAtlasSprite> getTexturesByName();

	@Accessor("animatedTexturesStates")
	List<SpriteContents.AnimationState> getAnimatedTexturesStates();

	@Accessor("maxMipLevel")
	int getMaxLevel();

	@Accessor("width")
	int callGetWidth();

	@Accessor("height")
	int callGetHeight();
}
