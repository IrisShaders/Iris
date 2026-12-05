package net.irisshaders.iris.targets.backed;

import com.mojang.blaze3d.platform.NativeImage;
import net.irisshaders.iris.gl.sampler.GlSampler;
import net.irisshaders.iris.gl.texture.TextureAccess;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.shaderpack.texture.CustomTextureData;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.util.function.IntSupplier;

public class NativeImageBackedCustomTexture extends NativeImageBackedTexture implements TextureAccess {
	private final boolean shouldBlur;
	private final boolean shouldClamp;

	public NativeImageBackedCustomTexture(CustomTextureData.PngData textureData) throws IOException {
		super(() -> "PNG Texture", create(textureData.getContent()));

		this.shouldBlur = textureData.getFilteringData().shouldBlur();
		this.shouldClamp = textureData.getFilteringData().shouldClamp();
	}

	private static NativeImage create(byte[] content) throws IOException {
		var buffer = MemoryUtil.memAlloc(content.length);
		try {
			return NativeImage.read(buffer.put(content).flip());
		} finally {
			MemoryUtil.memFree(buffer);
		}
	}

	private int getId() {
		return this.getTexture().iris$getGlId();
	}

	@Override
	public TextureType getType() {
		return TextureType.TEXTURE_2D;
	}

	@Override
	public IntSupplier getTextureId() {
		return this::getId;
	}

	@Override
	public GlSampler getSampling() {
		if (shouldClamp) {
			if (shouldBlur) {
				return GlSampler.LINEAR;
			} else {
				return GlSampler.NEAREST;
			}
		} else {
			if (shouldBlur) {
				return GlSampler.LINEAR_REPEAT;
			} else {
				return GlSampler.NEAREST_REPEAT;
			}
		}
	}
}
