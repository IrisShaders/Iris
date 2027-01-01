package net.irisshaders.iris.pipeline;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMaps;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.sampler.GlSampler;
import net.irisshaders.iris.gl.sampler.SamplerHolder;
import net.irisshaders.iris.gl.texture.InternalTextureFormat;
import net.irisshaders.iris.gl.texture.TextureAccess;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.gl.texture.TextureWrapper;
import net.irisshaders.iris.mixin.texture.TextureManagerAccessor;
import net.irisshaders.iris.pbr.texture.PBRTextureHolder;
import net.irisshaders.iris.pbr.texture.PBRTextureManager;
import net.irisshaders.iris.pbr.texture.PBRType;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.shaderpack.texture.CustomTextureData;
import net.irisshaders.iris.shaderpack.texture.TextureFilteringData;
import net.irisshaders.iris.shaderpack.texture.TextureStage;
import net.irisshaders.iris.targets.backed.NativeImageBackedCustomTexture;
import net.irisshaders.iris.targets.backed.NativeImageBackedNoiseTexture;
import net.irisshaders.iris.targets.backed.RawTexture;
import net.minecraft.IdentifierException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.apache.commons.io.FilenameUtils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.function.IntSupplier;

public class CustomTextureManager {
	private final EnumMap<TextureStage, Object2ObjectMap<String, TextureAccess>> customTextureIdMap = new EnumMap<>(TextureStage.class);
	private final Object2ObjectMap<String, TextureAccess> irisCustomTextures = new Object2ObjectOpenHashMap<>();
	private final TextureAccess noise;

	private final List<AbstractTexture> ownedTextures = new ArrayList<>();
	private final List<RawTexture> ownedRawTextures = new ArrayList<>();
	private boolean destroyed;

	public CustomTextureManager(PackDirectives packDirectives,
		EnumMap<TextureStage, Object2ObjectMap<String, CustomTextureData>> customTextureDataMap,
		Object2ObjectMap<String, CustomTextureData> irisCustomTextureDataMap, CustomTextureData customNoiseTextureData) {
		try {
			customTextureDataMap.forEach((textureStage, customTextureStageDataMap) -> {
				Object2ObjectMap<String, TextureAccess> customTextureIds = new Object2ObjectOpenHashMap<>();
				customTextureStageDataMap.forEach((samplerName, textureData) -> {
					try {
						String errorMessage = "Unable to parse the image data for the custom texture on stage "
							+ textureStage + ", sampler " + samplerName;
						customTextureIds.put(samplerName, this.prepareCustomTexture(textureData, errorMessage));
					} catch (IdentifierException e) {
						Iris.logger.error(
							"Unable to parse the image data for the custom texture on stage " + textureStage + ", sampler " + samplerName,
							e);
					}
				});

				this.customTextureIdMap.put(textureStage, customTextureIds);
			});

			irisCustomTextureDataMap.forEach((name, texture) -> {
				try {
					String errorMessage = "Unable to parse the image data for the custom texture on sampler " + name;
					this.irisCustomTextures.put(name, this.prepareCustomTexture(texture, errorMessage));
				} catch (IdentifierException e) {
					Iris.logger.error("Unable to parse the image data for the custom texture on sampler " + name, e);
				}
			});

			if (customNoiseTextureData == null) {
				final int noiseTextureResolution = packDirectives.getNoiseTextureResolution();

				this.noise = new LazyTextureAccess(TextureType.TEXTURE_2D, GlSampler.LINEAR_REPEAT, false, () -> {
					NativeImageBackedNoiseTexture texture = new NativeImageBackedNoiseTexture(noiseTextureResolution);
					this.ownedTextures.add(texture);
					return texture;
				}, null);
			} else {
				this.noise = this.prepareCustomTexture(customNoiseTextureData, null);
			}
		} catch (RuntimeException | Error failure) {
			try {
				this.destroy();
			} catch (RuntimeException | Error suppressed) {
				failure.addSuppressed(suppressed);
			}

			throw failure;
		}
	}

	private static GlSampler pngSampler(TextureFilteringData filtering) {
		if (filtering.shouldClamp()) {
			return filtering.shouldBlur() ? GlSampler.LINEAR : GlSampler.NEAREST;
		} else {
			return filtering.shouldBlur() ? GlSampler.LINEAR_REPEAT : GlSampler.NEAREST_REPEAT;
		}
	}

	private static GlSampler rawSampler(TextureFilteringData filtering, InternalTextureFormat internal) {
		boolean blur = filtering.shouldBlur() && !internal.getPixelFormat().isInteger();
		return filtering.shouldClamp() ? (blur ? GlSampler.LINEAR : GlSampler.NEAREST)
			: (blur ? GlSampler.LINEAR_REPEAT : GlSampler.NEAREST_REPEAT);
	}

	private TextureAccess prepareCustomTexture(CustomTextureData textureData, String errorMessage) throws IdentifierException {
		if (textureData instanceof CustomTextureData.PngData pngData) {
			return new LazyTextureAccess(TextureType.TEXTURE_2D, pngSampler(pngData.getFilteringData()), false, () -> {
				NativeImageBackedCustomTexture texture = new NativeImageBackedCustomTexture(pngData);
				this.ownedTextures.add(texture);
				return texture;
			}, errorMessage);
		} else if (textureData instanceof CustomTextureData.LightmapMarker) {
			return new TextureWrapper(() -> Minecraft.getInstance().gameRenderer.levelLightmap(), TextureType.TEXTURE_2D);
		} else if (textureData instanceof CustomTextureData.RawData1D rawData1D) {
			return new LazyTextureAccess(TextureType.TEXTURE_1D,
				rawSampler(rawData1D.getFilteringData(), rawData1D.getInternalFormat()), true, () -> {
				RawTexture texture = new RawTexture(TextureType.TEXTURE_1D, rawData1D.getSizeX(), 0, 0, rawData1D.getInternalFormat(),
					rawData1D.getPixelFormat(), rawData1D.getPixelType(), rawData1D.getContent(), rawData1D.getFilteringData());
				this.ownedRawTextures.add(texture);
				return texture;
			}, errorMessage);
		} else if (textureData instanceof CustomTextureData.RawDataRect rawDataRect) {
			return new LazyTextureAccess(TextureType.TEXTURE_RECTANGLE,
				rawSampler(rawDataRect.getFilteringData(), rawDataRect.getInternalFormat()), true, () -> {
				RawTexture texture = new RawTexture(TextureType.TEXTURE_RECTANGLE, rawDataRect.getSizeX(), rawDataRect.getSizeY(), 0,
					rawDataRect.getInternalFormat(), rawDataRect.getPixelFormat(), rawDataRect.getPixelType(), rawDataRect.getContent(),
					rawDataRect.getFilteringData());
				this.ownedRawTextures.add(texture);
				return texture;
			}, errorMessage);
		} else if (textureData instanceof CustomTextureData.RawData2D rawData2D) {
			return new LazyTextureAccess(TextureType.TEXTURE_2D,
				rawSampler(rawData2D.getFilteringData(), rawData2D.getInternalFormat()), true, () -> {
				RawTexture texture = new RawTexture(TextureType.TEXTURE_2D, rawData2D.getSizeX(), rawData2D.getSizeY(), 0,
					rawData2D.getInternalFormat(), rawData2D.getPixelFormat(), rawData2D.getPixelType(), rawData2D.getContent(),
					rawData2D.getFilteringData());
				this.ownedRawTextures.add(texture);
				return texture;
			}, errorMessage);
		} else if (textureData instanceof CustomTextureData.RawData3D rawData3D) {
			return new LazyTextureAccess(TextureType.TEXTURE_3D,
				rawSampler(rawData3D.getFilteringData(), rawData3D.getInternalFormat()), true, () -> {
				RawTexture texture = new RawTexture(TextureType.TEXTURE_3D, rawData3D.getSizeX(), rawData3D.getSizeY(), rawData3D.getSizeZ(),
					rawData3D.getInternalFormat(), rawData3D.getPixelFormat(), rawData3D.getPixelType(), rawData3D.getContent(),
					rawData3D.getFilteringData());
				this.ownedRawTextures.add(texture);
				return texture;
			}, errorMessage);
		} else if (textureData instanceof CustomTextureData.ResourceData resourceData) {
			String namespace = resourceData.getNamespace();
			String location = resourceData.getLocation();

			String withoutExtension;
			int extensionIndex = FilenameUtils.indexOfExtension(location);
			if (extensionIndex != -1) {
				withoutExtension = location.substring(0, extensionIndex);
			} else {
				withoutExtension = location;
			}
			PBRType pbrType = PBRType.fromFileLocation(withoutExtension);

			if (pbrType != null) {
				location = location.substring(0, extensionIndex - pbrType.getSuffix().length()) + location.substring(extensionIndex);
			}

			Identifier textureLocation = Identifier.fromNamespaceAndPath(namespace, location);

			return new LazyTextureAccess(TextureType.TEXTURE_2D, GlSampler.MIPPED_NEAREST_REPEAT, false, () -> {
				TextureManager textureManager = Minecraft.getInstance().getTextureManager();
				textureManager.getTexture(textureLocation);
				var missingTexture = textureManager.getTexture(MissingTextureAtlasSprite.getLocation());
				var textures = ((TextureManagerAccessor) textureManager).iris$getTextures();

				return new TextureWrapper(() -> {
					AbstractTexture texture = textures.get(textureLocation);

					if (texture == null) {
						return missingTexture.getTextureView();
					}

					if (pbrType == null) {
						return texture.getTextureView();
					}

					PBRTextureHolder pbrHolder = PBRTextureManager.INSTANCE.getOrLoadHolder(texture.getTexture());
					AbstractTexture pbrTexture = switch (pbrType) {
						case NORMAL -> pbrHolder.normalTexture();
						case SPECULAR -> pbrHolder.specularTexture();
					};

					return pbrTexture.getTextureView();
				}, TextureType.TEXTURE_2D);
			}, errorMessage);
		}
		throw new IllegalArgumentException("Don't know texture type!");
	}

	public EnumMap<TextureStage, Object2ObjectMap<String, TextureAccess>> getCustomTextureIdMap() {
		return customTextureIdMap;
	}

	public Object2ObjectMap<String, TextureAccess> getCustomTextureIdMap(TextureStage stage) {
		return customTextureIdMap.getOrDefault(stage, Object2ObjectMaps.emptyMap());
	}

	public Object2ObjectMap<String, TextureAccess> getIrisCustomTextures() {
		return irisCustomTextures;
	}

	public TextureAccess getNoiseTexture() {
		return noise;
	}

	public void destroy() {
		this.destroyed = true;
		this.ownedTextures.forEach(AbstractTexture::close);
		this.ownedTextures.clear();
		this.ownedRawTextures.forEach(RawTexture::destroy);
		this.ownedRawTextures.clear();
	}

	@FunctionalInterface
	private interface TextureFactory {
		TextureAccess create() throws IOException;
	}

	private final class LazyTextureAccess implements TextureAccess {
		private final TextureType type;
		private final GlSampler sampling;
		private final boolean raw;
		private final TextureFactory factory;
		private final String errorMessage;
		private TextureAccess delegate;
		private boolean failed;

		private LazyTextureAccess(TextureType type, GlSampler sampling, boolean raw, TextureFactory factory, String errorMessage) {
			this.type = type;
			this.sampling = sampling;
			this.raw = raw;
			this.factory = factory;
			this.errorMessage = errorMessage;
		}

		@Override
		public boolean ensureUploaded() {
			if (CustomTextureManager.this.destroyed) {
				throw new IllegalStateException("CustomTextureManager is destroyed");
			}
			if (this.delegate != null) {
				return true;
			}
			if (this.failed) {
				return false;
			}
			try {
				this.delegate = this.factory.create();
				return true;
			} catch (IOException e) {
				this.failed = true;
				if (this.errorMessage == null) {
					throw new RuntimeException(e);
				}
				Iris.logger.error(this.errorMessage, e);
				return false;
			}
		}

		private TextureAccess requireDelegate() {
			if (CustomTextureManager.this.destroyed) {
				throw new IllegalStateException("CustomTextureManager is destroyed");
			}
			if (this.delegate == null && !this.ensureUploaded()) {
				throw new IllegalStateException("Custom texture failed to upload");
			}
			return this.delegate;
		}

		@Override
		public TextureType getType() {
			return this.type;
		}

		@Override
		public GpuTextureView getTextureView() {
			return this.requireDelegate().getTextureView();
		}

		@Override
		public SamplerHolder.TextureBinding samplerBinding() {
			if (this.raw) {
				return new SamplerHolder.TextureBinding(this, null, this::getSampling, null,
					() -> ((RawTexture) this.requireDelegate()).image());
			}
			return TextureAccess.super.samplerBinding();
		}

		@Override
		public IntSupplier getTextureId() {
			return () -> this.requireDelegate().getTextureId().getAsInt();
		}

		@Override
		public GlSampler getSampling() {
			return this.sampling;
		}
	}
}
